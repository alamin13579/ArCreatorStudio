package com.alaminitbd.onecreatorsoft.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import com.alaminitbd.onecreatorsoft.audio.dsp.AudioDspSettings
import com.alaminitbd.onecreatorsoft.audio.dsp.AudioProcessingPipeline
import com.alaminitbd.onecreatorsoft.audio.model.AudioClip
import com.alaminitbd.onecreatorsoft.audio.model.AudioEffectConfig
import com.alaminitbd.onecreatorsoft.audio.model.AudioExportConfig
import com.alaminitbd.onecreatorsoft.audio.model.AudioExportFormat
import com.alaminitbd.onecreatorsoft.audio.model.AudioTrack
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class AudioRenderEngine(private val context: Context) {
    private val TAG = "AudioRenderEngine"
    private val isCancelled = AtomicBoolean(false)

    fun cancelExport() {
        isCancelled.set(true)
    }

    suspend fun renderMix(
        projectId: String,
        tracks: List<AudioTrack>,
        config: AudioExportConfig = AudioExportConfig(),
        effectsConfig: AudioEffectConfig = AudioEffectConfig(),
        dspSettings: AudioDspSettings? = null,
        onProgress: (Float, String) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        isCancelled.set(false)

        val activeClips = mutableListOf<AudioClip>()
        val hasSolo = tracks.any { it.isSolo }

        for (track in tracks) {
            val shouldInclude = if (hasSolo) track.isSolo else !track.isMuted
            if (shouldInclude) {
                for (clip in track.clips) {
                    if (!clip.isMuted) {
                        activeClips.add(clip.copy(volume = clip.volume * track.volume))
                    }
                }
            }
        }

        if (activeClips.isEmpty()) {
            Log.w(TAG, "No active audio clips to render")
            onProgress(0f, "Error: Timeline has no active audio clips")
            return@withContext null
        }

        // Storage verification
        val availableBytes = ProjectStorageManager.getAvailableStorageBytes(context)
        if (availableBytes < 20L * 1024 * 1024) {
            onProgress(0f, "Error: Insufficient storage space on device")
            return@withContext null
        }

        onProgress(0.05f, "Calculating timeline boundaries...")
        val totalDurationMs = activeClips.maxOfOrNull { it.timelineStartMs + it.durationMs } ?: 5000L
        val sampleRate = config.sampleRate
        val channels = config.channels
        val bytesPerSample = 2 // 16-bit PCM
        val bytesPerFrame = channels * bytesPerSample

        val totalFrames = (totalDurationMs * sampleRate / 1000L).toInt()
        val totalBytes = totalFrames.toLong() * bytesPerFrame

        val exportsDir = ProjectStorageManager.getProjectFolderDir(context, projectId, ProjectStorageManager.FOLDER_EXPORTS)
        val baseFileName = if (config.customFileName.isNotBlank()) config.customFileName else "AUDIO_MIX_${System.currentTimeMillis()}"
        val tempPcmFile = File(exportsDir, "temp_mix_${System.currentTimeMillis()}.pcm")
        val finalWavFile = File(exportsDir, "$baseFileName.wav")

        try {
            onProgress(0.15f, "Allocating master mix buffer...")
            // Initialize PCM file with zero silence
            val chunkSize = 64 * 1024
            val silenceBuffer = ByteArray(chunkSize)
            FileOutputStream(tempPcmFile).use { fos ->
                var written = 0L
                while (written < totalBytes && !isCancelled.get()) {
                    val toWrite = min(chunkSize.toLong(), totalBytes - written).toInt()
                    fos.write(silenceBuffer, 0, toWrite)
                    written += toWrite
                }
            }

            if (isCancelled.get()) {
                tempPcmFile.delete()
                return@withContext null
            }

            // Mix each clip into the temp PCM file
            val raf = RandomAccessFile(tempPcmFile, "rw")
            for ((idx, clip) in activeClips.withIndex()) {
                if (isCancelled.get()) {
                    raf.close()
                    tempPcmFile.delete()
                    return@withContext null
                }

                val clipProgressBase = 0.2f + (idx.toFloat() / activeClips.size) * 0.6f
                onProgress(clipProgressBase, "Mixing clip ${idx + 1}/${activeClips.size}: ${clip.displayName}")

                mixClipIntoMaster(clip, raf, sampleRate, channels)
            }
            raf.close()

            if (isCancelled.get()) {
                tempPcmFile.delete()
                return@withContext null
            }

            // Apply unified Phase 04.6 DSP effects pipeline if enabled
            val effectiveDspSettings = dspSettings ?: AudioDspSettings.fromLegacyEffectConfig(effectsConfig)
            val pcmToFinalize = if (effectiveDspSettings.hasAnyActiveEffect()) {
                onProgress(0.80f, "Applying master DSP pipeline (NR / EQ / Dynamics / Limiter)...")
                val dspPcmFile = File(exportsDir, "temp_dsp_${System.currentTimeMillis()}.pcm")
                val pipeline = AudioProcessingPipeline(effectiveDspSettings)
                val success = pipeline.processRawPcmFile(
                    inputPcm = tempPcmFile,
                    outputPcm = dspPcmFile,
                    sampleRate = sampleRate,
                    channels = channels,
                    cancelFlag = isCancelled
                )
                tempPcmFile.delete()
                if (!success) {
                    dspPcmFile.delete()
                    return@withContext null
                }
                dspPcmFile
            } else {
                tempPcmFile
            }

            if (isCancelled.get()) {
                pcmToFinalize.delete()
                return@withContext null
            }

            onProgress(0.88f, "Finalizing audio container (${config.format.label})...")

            if (config.format == AudioExportFormat.WAV_PCM) {
                // Write standard 44-byte RIFF WAV Header
                writeWavHeader(pcmToFinalize, finalWavFile, sampleRate, channels, 16)
                pcmToFinalize.delete()

                if (finalWavFile.exists() && finalWavFile.length() > 44) {
                    onProgress(1.0f, "Audio mix exported successfully!")
                    finalWavFile
                } else {
                    finalWavFile.delete()
                    null
                }
            } else {
                // AAC / M4A Encoding
                val finalAacFile = File(exportsDir, "$baseFileName.m4a")
                val success = encodePcmToAac(pcmToFinalize, finalAacFile, sampleRate, channels, config.bitrateKbps * 1000)
                pcmToFinalize.delete()

                if (success && finalAacFile.exists() && finalAacFile.length() > 0) {
                    onProgress(1.0f, "AAC audio mix exported successfully!")
                    finalAacFile
                } else {
                    finalAacFile.delete()
                    null
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Audio rendering mix failed", e)
            tempPcmFile.delete()
            finalWavFile.delete()
            null
        }
    }

    private fun mixClipIntoMaster(
        clip: AudioClip,
        raf: RandomAccessFile,
        sampleRate: Int,
        masterChannels: Int
    ) {
        val uri = Uri.parse(clip.localUri)
        val file = if (uri.scheme == "file") File(uri.path ?: return) else null
        if (file == null || !file.exists()) return

        val clipStartOffsetFrames = (clip.timelineStartMs * sampleRate / 1000L).toInt()
        val clipDurationFrames = (clip.durationMs * sampleRate / 1000L).toInt()
        val fadeInFrames = (clip.fadeInMs * sampleRate / 1000L).toInt()
        val fadeOutFrames = (clip.fadeOutMs * sampleRate / 1000L).toInt()

        val startBytePos = clipStartOffsetFrames.toLong() * masterChannels * 2
        raf.seek(startBytePos)

        val isWav = file.name.endsWith(".wav", ignoreCase = true)
        var srcChannels = 2
        var pcmSourceFile = file
        var tempDecodedFile: File? = null
        var dataSkipBytes = 44L

        if (isWav) {
            try {
                RandomAccessFile(file, "r").use { wraf ->
                    if (wraf.length() >= 44) {
                        wraf.seek(22)
                        val ch = wraf.readByte().toInt() and 0xFF or ((wraf.readByte().toInt() and 0xFF) shl 8)
                        if (ch in 1..2) srcChannels = ch
                    }
                }
            } catch (ignored: Exception) {}
        } else {
            val decoded = decodeAudioToPcm(file)
            if (decoded != null) {
                tempDecodedFile = decoded.first
                pcmSourceFile = decoded.first
                srcChannels = decoded.second
                dataSkipBytes = 0L
            }
        }

        val inputStream = FileInputStream(pcmSourceFile)
        if (dataSkipBytes > 0) {
            inputStream.skip(dataSkipBytes)
        }

        val srcFrameBytes = srcChannels * 2
        val masterFrameBytes = masterChannels * 2
        val framesPerBatch = 1024
        val sourceBuffer = ByteArray(framesPerBatch * srcFrameBytes)
        val masterBuffer = ByteArray(framesPerBatch * masterFrameBytes)

        var framesProcessed = 0
        try {
            while (framesProcessed < clipDurationFrames && !isCancelled.get()) {
                val framesToProcess = min(framesPerBatch, clipDurationFrames - framesProcessed)
                val srcBytesToRead = framesToProcess * srcFrameBytes
                val srcBytesRead = inputStream.read(sourceBuffer, 0, srcBytesToRead)
                if (srcBytesRead <= 0) break

                val actualFramesRead = srcBytesRead / srcFrameBytes
                val masterBytesNeeded = actualFramesRead * masterFrameBytes

                val currentMasterPos = raf.filePointer
                val masterBytesRead = raf.read(masterBuffer, 0, masterBytesNeeded)
                raf.seek(currentMasterPos)

                val sourceBb = ByteBuffer.wrap(sourceBuffer, 0, srcBytesRead).order(ByteOrder.LITTLE_ENDIAN)
                val masterBb = ByteBuffer.wrap(masterBuffer, 0, if (masterBytesRead > 0) masterBytesRead else masterBytesNeeded).order(ByteOrder.LITTLE_ENDIAN)
                val outputBb = ByteBuffer.allocate(masterBytesNeeded).order(ByteOrder.LITTLE_ENDIAN)

                for (i in 0 until actualFramesRead) {
                    val frameIdx = framesProcessed + i

                    // Compute Fade Multiplier
                    var fadeMult = 1.0f
                    if (fadeInFrames > 0 && frameIdx < fadeInFrames) {
                        fadeMult = frameIdx.toFloat() / fadeInFrames
                    } else if (fadeOutFrames > 0 && frameIdx > (clipDurationFrames - fadeOutFrames)) {
                        fadeMult = (clipDurationFrames - frameIdx).toFloat() / fadeOutFrames
                    }

                    val clipGain = clip.volume * fadeMult

                    val srcLeft: Int
                    val srcRight: Int
                    if (srcChannels == 1) {
                        val monoSample = sourceBb.short.toInt()
                        srcLeft = monoSample
                        srcRight = monoSample
                    } else {
                        srcLeft = sourceBb.short.toInt()
                        srcRight = sourceBb.short.toInt()
                    }

                    val masterLeft = if (masterBytesRead > 0) masterBb.short.toInt() else 0
                    val masterRight = if (masterBytesRead > 0 && masterChannels == 2) masterBb.short.toInt() else 0

                    val panLeftMult = if (clip.pan > 0) (1f - clip.pan) else 1f
                    val panRightMult = if (clip.pan < 0) (1f + clip.pan) else 1f

                    val mixedLeft = (masterLeft + (srcLeft * clipGain * panLeftMult)).toInt()
                    val clampedLeft = max(-32768, min(32767, mixedLeft)).toShort()
                    outputBb.putShort(clampedLeft)

                    if (masterChannels == 2) {
                        val mixedRight = (masterRight + (srcRight * clipGain * panRightMult)).toInt()
                        val clampedRight = max(-32768, min(32767, mixedRight)).toShort()
                        outputBb.putShort(clampedRight)
                    }
                }

                raf.write(outputBb.array(), 0, masterBytesNeeded)
                framesProcessed += actualFramesRead
            }
        } finally {
            try { inputStream.close() } catch (ignored: Exception) {}
            tempDecodedFile?.delete()
        }
    }

    private fun decodeAudioToPcm(sourceFile: File): Pair<File, Int>? {
        return try {
            val extractor = MediaExtractor()
            extractor.setDataSource(sourceFile.absolutePath)
            var audioTrack = -1
            var channelCount = 2
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    break
                }
            }
            if (audioTrack == -1) {
                extractor.release()
                return null
            }

            extractor.selectTrack(audioTrack)
            val trackFormat = extractor.getTrackFormat(audioTrack)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(trackFormat, null, null, 0)
            decoder.start()

            val tempFile = File.createTempFile("decoded_src_", ".pcm", context.cacheDir)
            val fos = FileOutputStream(tempFile)
            val bufferInfo = MediaCodec.BufferInfo()
            var isEos = false

            while (!isCancelled.get()) {
                if (!isEos) {
                    val inIdx = decoder.dequeueInputBuffer(5000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx) ?: continue
                        inBuf.clear()
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            isEos = true
                        } else {
                            val pts = extractor.sampleTime
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(bufferInfo, 5000L)
                if (outIdx >= 0) {
                    val outBuf = decoder.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val chunk = ByteArray(bufferInfo.size)
                        outBuf.get(chunk)
                        fos.write(chunk)
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && isEos) {
                    break
                }
            }

            fos.flush()
            fos.close()
            decoder.stop()
            decoder.release()
            extractor.release()

            if (tempFile.exists() && tempFile.length() > 0) {
                Pair(tempFile, channelCount)
            } else {
                tempFile.delete()
                null
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Audio decoding not supported or fallback: ${e.message}")
            null
        }
    }

    // Legacy applyDspEffects method replaced by unified AudioProcessingPipeline.processRawPcmFile above.

    private fun writeWavHeader(
        pcmFile: File,
        wavFile: File,
        sampleRate: Int,
        channels: Int,
        bitDepth: Int
    ) {
        val pcmSize = pcmFile.length()
        val totalDataLen = pcmSize + 36
        val byteRate = sampleRate * channels * (bitDepth / 8)

        val header = ByteArray(44)
        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xffL).toByte()
        header[5] = ((totalDataLen shr 8) and 0xffL).toByte()
        header[6] = ((totalDataLen shr 16) and 0xffL).toByte()
        header[7] = ((totalDataLen shr 24) and 0xffL).toByte()
        header[8] = 'W'.code.toByte()
        header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte()
        header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte()
        header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte()
        header[15] = ' '.code.toByte()
        header[16] = 16
        header[17] = 0
        header[18] = 0
        header[19] = 0
        header[20] = 1 // PCM
        header[21] = 0
        header[22] = channels.toByte()
        header[23] = 0
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = (channels * (bitDepth / 8)).toByte()
        header[33] = 0
        header[34] = bitDepth.toByte()
        header[35] = 0
        header[36] = 'd'.code.toByte()
        header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte()
        header[39] = 'a'.code.toByte()
        header[40] = (pcmSize and 0xffL).toByte()
        header[41] = ((pcmSize shr 8) and 0xffL).toByte()
        header[42] = ((pcmSize shr 16) and 0xffL).toByte()
        header[43] = ((pcmSize shr 24) and 0xffL).toByte()

        FileOutputStream(wavFile).use { fos ->
            fos.write(header)
            pcmFile.inputStream().use { fis ->
                val buf = ByteArray(64 * 1024)
                var read: Int
                while (fis.read(buf).also { read = it } != -1) {
                    fos.write(buf, 0, read)
                }
            }
            fos.flush()
        }
    }

    private fun encodePcmToAac(
        pcmFile: File,
        outputM4aFile: File,
        sampleRate: Int,
        channels: Int,
        bitrate: Int
    ): Boolean {
        return try {
            val mime = "audio/mp4a-latm"
            val format = MediaFormat.createAudioFormat(mime, sampleRate, channels).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_AAC_PROFILE, android.media.MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }

            val codec = MediaCodec.createEncoderByType(mime)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            val muxer = MediaMuxer(outputM4aFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var audioTrackIndex = -1
            var isMuxerStarted = false

            val fis = FileInputStream(pcmFile)
            val bufferInfo = MediaCodec.BufferInfo()
            val inputChunk = ByteArray(4096)
            var isInputEof = false
            var presentationTimeUs = 0L

            while (true) {
                if (!isInputEof) {
                    val inputBufIndex = codec.dequeueInputBuffer(10000L)
                    if (inputBufIndex >= 0) {
                        val inputBuf = codec.getInputBuffer(inputBufIndex) ?: continue
                        inputBuf.clear()
                        val bytesRead = fis.read(inputChunk)
                        if (bytesRead <= 0) {
                            codec.queueInputBuffer(inputBufIndex, 0, 0, presentationTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            isInputEof = true
                        } else {
                            inputBuf.put(inputChunk, 0, bytesRead)
                            codec.queueInputBuffer(inputBufIndex, 0, bytesRead, presentationTimeUs, 0)
                            presentationTimeUs += (bytesRead.toLong() * 1_000_000L) / (sampleRate * channels * 2)
                        }
                    }
                }

                val outputBufIndex = codec.dequeueOutputBuffer(bufferInfo, 10000L)
                if (outputBufIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val newFormat = codec.outputFormat
                    audioTrackIndex = muxer.addTrack(newFormat)
                    muxer.start()
                    isMuxerStarted = true
                } else if (outputBufIndex >= 0) {
                    val outputBuf = codec.getOutputBuffer(outputBufIndex)
                    if (outputBuf != null && bufferInfo.size > 0 && isMuxerStarted) {
                        outputBuf.position(bufferInfo.offset)
                        outputBuf.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(audioTrackIndex, outputBuf, bufferInfo)
                    }
                    codec.releaseOutputBuffer(outputBufIndex, false)

                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                } else if (outputBufIndex == MediaCodec.INFO_TRY_AGAIN_LATER && isInputEof) {
                    break
                }
            }

            fis.close()
            codec.stop()
            codec.release()

            if (isMuxerStarted) {
                muxer.stop()
                muxer.release()
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "PCM to AAC encoding failed", e)
            false
        }
    }
}
