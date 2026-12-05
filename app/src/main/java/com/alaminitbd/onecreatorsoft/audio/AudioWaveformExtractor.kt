package com.alaminitbd.onecreatorsoft.audio

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

object AudioWaveformExtractor {
    private const val TAG = "AudioWaveformExtractor"
    private const val DEFAULT_SAMPLE_COUNT = 60
    private val waveformCache = LruCache<String, List<Float>>(50)

    suspend fun extractWaveform(
        context: Context,
        uriString: String,
        samplePoints: Int = DEFAULT_SAMPLE_COUNT
    ): List<Float> = withContext(Dispatchers.IO) {
        val cacheKey = "$uriString-$samplePoints"
        val cached = waveformCache.get(cacheKey)
        if (cached != null) return@withContext cached

        val amplitudes = mutableListOf<Float>()
        try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                val file = File(uri.path ?: return@withContext generateDefaultWaveform(samplePoints))
                if (!file.exists() || file.length() < 44) {
                    return@withContext generateDefaultWaveform(samplePoints)
                }

                if (file.name.endsWith(".wav", ignoreCase = true)) {
                    extractFromWavFile(file, samplePoints, amplitudes)
                } else {
                    extractUsingMediaExtractor(context, uri, samplePoints, amplitudes)
                }
            } else {
                extractUsingMediaExtractor(context, uri, samplePoints, amplitudes)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Waveform extraction failed for $uriString, using default outline", e)
            return@withContext generateDefaultWaveform(samplePoints)
        }

        if (amplitudes.isEmpty()) {
            val fallback = generateDefaultWaveform(samplePoints)
            waveformCache.put(cacheKey, fallback)
            fallback
        } else {
            // Normalize amplitudes to [0.1f, 1.0f]
            val maxAmp = amplitudes.maxOrNull() ?: 1.0f
            val normalized = if (maxAmp > 0f) {
                amplitudes.map { (it / maxAmp).coerceIn(0.08f, 1.0f) }
            } else {
                generateDefaultWaveform(samplePoints)
            }
            waveformCache.put(cacheKey, normalized)
            normalized
        }
    }

    private fun extractFromWavFile(file: File, samplePoints: Int, output: MutableList<Float>) {
        val fileLength = file.length()
        val dataBytes = fileLength - 44 // Skip 44-byte WAV header
        if (dataBytes <= 0) return

        val bytesPerBucket = (dataBytes / samplePoints).coerceAtLeast(2).toInt()
        val buffer = ByteArray(bytesPerBucket)

        FileInputStream(file).use { fis ->
            fis.skip(44) // Skip header
            for (i in 0 until samplePoints) {
                val bytesRead = fis.read(buffer)
                if (bytesRead <= 0) break

                var maxVal = 0
                val shortCount = bytesRead / 2
                val byteBuffer = ByteBuffer.wrap(buffer, 0, bytesRead).order(ByteOrder.LITTLE_ENDIAN)
                for (j in 0 until shortCount) {
                    val sample = byteBuffer.short.toInt()
                    val absSample = abs(sample)
                    if (absSample > maxVal) {
                        maxVal = absSample
                    }
                }
                output.add((maxVal.toFloat() / 32768f).coerceIn(0.05f, 1.0f))
            }
        }
    }

    private fun extractUsingMediaExtractor(
        context: Context,
        uri: Uri,
        samplePoints: Int,
        output: MutableList<Float>
    ) {
        val extractor = MediaExtractor()
        try {
            if (uri.scheme == "file") {
                extractor.setDataSource(uri.path ?: return)
            } else {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    extractor.setDataSource(pfd.fileDescriptor)
                } ?: return
            }

            var audioTrack = -1
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    break
                }
            }

            if (audioTrack == -1) {
                extractor.release()
                return
            }

            extractor.selectTrack(audioTrack)
            val buffer = ByteBuffer.allocate(32 * 1024)

            var sampleIdx = 0
            while (extractor.readSampleData(buffer, 0) >= 0 && output.size < samplePoints) {
                val sampleSize = buffer.remaining()
                var maxSample = 0
                for (k in 0 until sampleSize step 4) {
                    if (k + 1 < sampleSize) {
                        val valShort = abs(buffer.getShort(k).toInt())
                        if (valShort > maxSample) {
                            maxSample = valShort
                        }
                    }
                }
                output.add((maxSample.toFloat() / 32768f).coerceIn(0.05f, 1.0f))
                extractor.advance()
                sampleIdx++
            }
            extractor.release()
        } catch (e: Exception) {
            Log.w(TAG, "MediaExtractor extraction encountered error", e)
            extractor.release()
        }
    }

    fun generateDefaultWaveform(count: Int = DEFAULT_SAMPLE_COUNT): List<Float> {
        return (0 until count).map { i ->
            val sinVal = abs(Math.sin(i * 0.28).toFloat() * 0.6f + Math.cos(i * 0.12).toFloat() * 0.3f)
            sinVal.coerceIn(0.12f, 0.95f)
        }
    }
}
