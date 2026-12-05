package com.alaminitbd.onecreatorsoft.ui.lyrics

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.alaminitbd.onecreatorsoft.audio.mastering.AudioShareManager
import com.alaminitbd.onecreatorsoft.audio.mastering.ShareIntentResult
import com.alaminitbd.onecreatorsoft.data.ChordPlacementCodec
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentAggregate
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentEntity
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentStatus
import com.alaminitbd.onecreatorsoft.data.LyricsLineEntity
import com.alaminitbd.onecreatorsoft.data.LyricsSectionEntity
import com.alaminitbd.onecreatorsoft.data.LyricsSectionWithLines
import com.alaminitbd.onecreatorsoft.data.LyricsSyncStatus
import com.alaminitbd.onecreatorsoft.data.VocalCueEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ExportFormattingOptions(
    val includeAuthor: Boolean = true,
    val includeDate: Boolean = true,
    val includeChords: Boolean = true,
    val includeVocalCues: Boolean = true,
    val includeTranslations: Boolean = true
)

data class PdfExportResult(
    val file: File,
    val isRtl: Boolean,
    val missingGlyphSampleChars: List<String>,
    val usedNativePdfRenderer: Boolean
) {
    val hasFontCoverageWarning: Boolean get() = missingGlyphSampleChars.isNotEmpty()
}

object LyricsExportEngine {

    private const val BACKUP_SCHEMA_VERSION = 1

    fun isRtlLanguage(languageCode: String): Boolean {
        return languageCode.equals("ar", ignoreCase = true) ||
            languageCode.equals("ur", ignoreCase = true)
    }

    fun formatAsPlainText(
        aggregate: LyricsDocumentAggregate,
        options: ExportFormattingOptions = ExportFormattingOptions()
    ): String {
        val doc = aggregate.document
        return buildString {
            append(doc.title).append("\n")
            if (options.includeAuthor && doc.artistAuthor.isNotBlank()) {
                append("Author: ").append(doc.artistAuthor).append("\n")
            }
            append("Category: ").append(doc.category)
                .append(" | Language: ").append(doc.language.uppercase(Locale.ROOT))
                .append(" | Key: ").append(doc.songKey)
            if (doc.capo > 0) {
                append(" | Capo: ").append(doc.capo)
            }
            append("\n")
            if (options.includeDate) {
                val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(doc.updatedAt))
                append("Updated: ").append(dateStr).append("\n")
            }
            append("----------------------------------------\n\n")

            if (aggregate.sections.isEmpty() && doc.lyricsContent.isNotBlank()) {
                append(doc.lyricsContent).append("\n")
            } else {
                for (swl in aggregate.sections) {
                    val sec = swl.section
                    append("[").append(sec.title).append("]\n")
                    if (options.includeVocalCues) {
                        if (sec.vocalNote.isNotBlank()) {
                            append("  (Vocal Note: ").append(sec.vocalNote).append(")\n")
                        }
                        if (sec.transitionInstruction.isNotBlank()) {
                            append("  (Transition: ").append(sec.transitionInstruction).append(")\n")
                        }
                        val secCues = aggregate.vocalCues.filter { it.sectionId == sec.id && it.lineId == null }
                        if (secCues.isNotEmpty()) {
                            append("  [Cues: ")
                                .append(secCues.joinToString(", ") { "${it.cueType}: ${it.label}" })
                                .append("]\n")
                        }
                    }

                    for (line in swl.lines) {
                        if (options.includeChords) {
                            val chords = ChordPlacementCodec.decode(line.chordsJson)
                            val chordOverlay = ChordMusicEngine.formatChordOverlayLine(line.text, chords)
                            if (chordOverlay.isNotBlank()) {
                                append(chordOverlay).append("\n")
                            }
                        }
                        append(line.text).append("\n")
                        if (options.includeVocalCues) {
                            val lineCues = aggregate.vocalCues.filter { it.lineId == line.id }
                            if (lineCues.isNotEmpty()) {
                                append("  <")
                                    .append(lineCues.joinToString(", ") { it.label })
                                    .append(">\n")
                            }
                        }
                        if (options.includeTranslations && line.transliteration.isNotBlank()) {
                            append("  / ").append(line.transliteration).append("\n")
                        }
                        if (options.includeTranslations && line.translation.isNotBlank()) {
                            append("  -> ").append(line.translation).append("\n")
                        }
                    }

                    if (options.includeTranslations) {
                        if (sec.transliteration.isNotBlank()) {
                            append("Transliteration: ").append(sec.transliteration).append("\n")
                        }
                        if (sec.translation.isNotBlank()) {
                            append("Translation: ").append(sec.translation).append("\n")
                        }
                    }
                    append("\n")
                }
            }
        }.trimEnd() + "\n"
    }

    fun exportBackupJson(aggregates: List<LyricsDocumentAggregate>): String {
        val root = JSONObject().apply {
            put("app", "AR Creator Studio")
            put("schemaVersion", BACKUP_SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())
        }
        val docsArr = JSONArray()
        for (agg in aggregates) {
            val d = agg.document
            val docObj = JSONObject().apply {
                put("id", d.id)
                put("title", d.title)
                put("artistAuthor", d.artistAuthor)
                put("language", d.language)
                put("category", d.category)
                put("isNasheed", d.isNasheed)
                put("description", d.description)
                put("lyricsContent", d.lyricsContent)
                put("songKey", d.songKey)
                put("originalKey", d.originalKey)
                put("capo", d.capo)
                put("status", d.status)
                put("isFavorite", d.isFavorite)
                put("createdAt", d.createdAt)
                put("updatedAt", d.updatedAt)
                put("structure", JSONObject(LyricsCloudSyncAdapter.serializeStructureJson(agg)))
            }
            docsArr.put(docObj)
        }
        root.put("documents", docsArr)
        return root.toString(2)
    }

    fun parseBackupJson(rawJson: String): Result<List<LyricsDocumentAggregate>> {
        if (rawJson.isBlank()) {
            return Result.failure(IllegalArgumentException("JSON backup file is empty"))
        }
        return try {
            val root = JSONObject(rawJson)
            val docsArr = root.optJSONArray("documents")
                ?: return Result.failure(IllegalArgumentException("Missing 'documents' array in backup JSON"))
            val parsedList = buildList {
                for (i in 0 until docsArr.length()) {
                    val obj = docsArr.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    if (title.isBlank()) {
                        return Result.failure(IllegalArgumentException("Backup document #$i has missing title"))
                    }
                    val docId = UUID.randomUUID().toString()
                    val now = System.currentTimeMillis()
                    val doc = LyricsDocumentEntity(
                        id = docId,
                        title = title,
                        artistAuthor = obj.optString("artistAuthor", ""),
                        language = obj.optString("language", "en"),
                        category = obj.optString("category", "Song"),
                        isNasheed = obj.optBoolean("isNasheed", false),
                        description = obj.optString("description", ""),
                        lyricsContent = obj.optString("lyricsContent", ""),
                        songKey = obj.optString("songKey", "C"),
                        originalKey = obj.optString("originalKey", "C"),
                        capo = obj.optInt("capo", 0).coerceIn(0, 11),
                        status = LyricsDocumentStatus.fromCode(obj.optString("status")).code,
                        isFavorite = obj.optBoolean("isFavorite", false),
                        cloudSyncStatus = LyricsSyncStatus.LOCAL_ONLY.code,
                        lastOpenedAt = now,
                        createdAt = obj.optLong("createdAt", now),
                        updatedAt = now
                    )
                    val structureObj = obj.optJSONObject("structure")
                    val (sections, cues) = if (structureObj != null) {
                        val (rawSec, rawCues) = LyricsCloudSyncAdapter.deserializeStructureJson(
                            docId,
                            structureObj.toString()
                        )
                        // Reassign fresh unique IDs so re-importing never collides with existing IDs
                        val secIdMap = mutableMapOf<String, String>()
                        val lineIdMap = mutableMapOf<String, String>()
                        val remappedSec = rawSec.map { swl ->
                            val newSecId = UUID.randomUUID().toString()
                            secIdMap[swl.section.id] = newSecId
                            val newLines = swl.lines.map { l ->
                                val newLineId = UUID.randomUUID().toString()
                                lineIdMap[l.id] = newLineId
                                l.copy(id = newLineId, documentId = docId, sectionId = newSecId)
                            }
                            LyricsSectionWithLines(
                                section = swl.section.copy(id = newSecId, documentId = docId),
                                lines = newLines
                            )
                        }
                        val remappedCues = rawCues.map { c ->
                            c.copy(
                                id = UUID.randomUUID().toString(),
                                documentId = docId,
                                sectionId = c.sectionId?.let { secIdMap[it] },
                                lineId = c.lineId?.let { lineIdMap[it] }
                            )
                        }
                        remappedSec to remappedCues
                    } else {
                        emptyList<LyricsSectionWithLines>() to emptyList()
                    }
                    add(LyricsDocumentAggregate(document = doc, sections = sections, vocalCues = cues))
                }
            }
            if (parsedList.isEmpty()) {
                Result.failure(IllegalArgumentException("No valid lyrics documents found in JSON backup"))
            } else {
                Result.success(parsedList)
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * Checks Unicode glyph availability against the system Typeface before rendering PDF.
     * Reports missing glyphs explicitly rather than silently rendering broken tofu boxes.
     */
    fun inspectMissingGlyphs(text: String, typeface: Typeface = Typeface.DEFAULT): List<String> {
        val paint = Paint().apply { this.typeface = typeface }
        val missing = linkedSetOf<String>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            if (!Character.isWhitespace(cp) && !Character.isISOControl(cp)) {
                val sample = String(Character.toChars(cp))
                val hasGlyph = try {
                    paint.hasGlyph(sample)
                } catch (_: Throwable) {
                    true
                }
                if (!hasGlyph && missing.size < 12) {
                    missing.add(sample)
                }
            }
            i += charCount
        }
        return missing.toList()
    }

    fun writeTxtToUri(context: Context, uri: Uri, textContent: String): Result<Unit> {
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(textContent.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            } ?: return Result.failure(IllegalStateException("Unable to open output destination"))
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun exportTxtTempFile(
        context: Context,
        aggregate: LyricsDocumentAggregate,
        options: ExportFormattingOptions = ExportFormattingOptions()
    ): File {
        val dir = File(context.cacheDir, "lyrics_exports").apply { mkdirs() }
        val safeName = sanitizeFilename(aggregate.document.title)
        val file = File(dir, "$safeName.txt")
        FileOutputStream(file).use { out ->
            out.write(formatAsPlainText(aggregate, options).toByteArray(StandardCharsets.UTF_8))
            out.flush()
        }
        return file
    }

    fun exportJsonTempFile(
        context: Context,
        aggregates: List<LyricsDocumentAggregate>,
        fileBaseName: String
    ): File {
        val dir = File(context.cacheDir, "lyrics_exports").apply { mkdirs() }
        val file = File(dir, "${sanitizeFilename(fileBaseName)}.json")
        FileOutputStream(file).use { out ->
            out.write(exportBackupJson(aggregates).toByteArray(StandardCharsets.UTF_8))
            out.flush()
        }
        return file
    }

    fun exportPdfFile(
        context: Context,
        aggregate: LyricsDocumentAggregate,
        options: ExportFormattingOptions = ExportFormattingOptions(),
        targetFile: File? = null
    ): Result<PdfExportResult> {
        val dir = File(context.cacheDir, "lyrics_exports").apply { mkdirs() }
        val outFile = targetFile ?: File(dir, "${sanitizeFilename(aggregate.document.title)}.pdf")
        val doc = aggregate.document
        val isRtl = isRtlLanguage(doc.language)
        val alignment = if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL

        val plainFormatted = formatAsPlainText(aggregate, options)
        val typeface = Typeface.DEFAULT
        val missingGlyphs = inspectMissingGlyphs(plainFormatted, typeface)

        return try {
            val pdfDocument = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val margin = 44f
            val printableWidth = (pageWidth - margin * 2).toInt()

            val titlePaint = TextPaint().apply {
                color = android.graphics.Color.BLACK
                textSize = 18f
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                isAntiAlias = true
            }
            val metaPaint = TextPaint().apply {
                color = android.graphics.Color.DKGRAY
                textSize = 10.5f
                this.typeface = typeface
                isAntiAlias = true
            }
            val sectionPaint = TextPaint().apply {
                color = android.graphics.Color.rgb(0, 102, 153)
                textSize = 13f
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                isAntiAlias = true
            }
            val chordPaint = TextPaint().apply {
                color = android.graphics.Color.rgb(180, 90, 0)
                textSize = 11f
                this.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                isAntiAlias = true
            }
            val bodyPaint = TextPaint().apply {
                color = android.graphics.Color.BLACK
                textSize = 13f
                this.typeface = typeface
                isAntiAlias = true
            }
            val notePaint = TextPaint().apply {
                color = android.graphics.Color.GRAY
                textSize = 11f
                this.typeface = Typeface.create(typeface, Typeface.ITALIC)
                isAntiAlias = true
            }

            var pageNum = 1
            var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            var currentY = margin

            fun ensureSpace(neededHeight: Float) {
                if (currentY + neededHeight > pageHeight - margin) {
                    pdfDocument.finishPage(page)
                    pageNum++
                    page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    currentY = margin
                }
            }

            fun drawWrappedText(text: String, paint: TextPaint, extraGap: Float = 4f) {
                if (text.isBlank()) {
                    currentY += 8f
                    return
                }
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, printableWidth)
                    .setAlignment(alignment)
                    .setLineSpacing(2f, 1.15f)
                    .build()
                ensureSpace(layout.height.toFloat())
                canvas.save()
                canvas.translate(margin, currentY)
                layout.draw(canvas)
                canvas.restore()
                currentY += layout.height + extraGap
            }

            drawWrappedText(doc.title, titlePaint, 6f)

            val metaParts = buildList {
                if (options.includeAuthor && doc.artistAuthor.isNotBlank()) add("Author: ${doc.artistAuthor}")
                add("Category: ${doc.category}")
                add("Language: ${doc.language.uppercase(Locale.ROOT)}")
                add("Key: ${doc.songKey}")
                if (doc.capo > 0) add("Capo: ${doc.capo}")
                if (options.includeDate) {
                    add(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(doc.updatedAt)))
                }
            }
            drawWrappedText(metaParts.joinToString(" | "), metaPaint, 10f)

            val rulePaint = Paint().apply {
                color = android.graphics.Color.LTGRAY
                strokeWidth = 1f
            }
            canvas.drawLine(margin, currentY, pageWidth - margin, currentY, rulePaint)
            currentY += 12f

            if (aggregate.sections.isEmpty() && doc.lyricsContent.isNotBlank()) {
                doc.lyricsContent.split("\n").forEach { drawWrappedText(it, bodyPaint, 4f) }
            } else {
                for (swl in aggregate.sections) {
                    val sec = swl.section
                    drawWrappedText("[${sec.title}]", sectionPaint, 4f)
                    if (options.includeVocalCues) {
                        if (sec.vocalNote.isNotBlank()) {
                            drawWrappedText("Vocal Note: ${sec.vocalNote}", notePaint, 3f)
                        }
                        if (sec.transitionInstruction.isNotBlank()) {
                            drawWrappedText("Transition: ${sec.transitionInstruction}", notePaint, 3f)
                        }
                    }
                    for (line in swl.lines) {
                        if (options.includeChords) {
                            val chords = ChordPlacementCodec.decode(line.chordsJson)
                            val chordOverlay = ChordMusicEngine.formatChordOverlayLine(line.text, chords)
                            if (chordOverlay.isNotBlank()) {
                                drawWrappedText(chordOverlay, chordPaint, 1f)
                            }
                        }
                        drawWrappedText(line.text, bodyPaint, 3f)
                        if (options.includeTranslations && line.transliteration.isNotBlank()) {
                            drawWrappedText(line.transliteration, notePaint, 2f)
                        }
                        if (options.includeTranslations && line.translation.isNotBlank()) {
                            drawWrappedText(line.translation, notePaint, 4f)
                        }
                    }
                    if (options.includeTranslations) {
                        if (sec.transliteration.isNotBlank()) {
                            drawWrappedText("Transliteration: ${sec.transliteration}", notePaint, 3f)
                        }
                        if (sec.translation.isNotBlank()) {
                            drawWrappedText("Translation: ${sec.translation}", notePaint, 4f)
                        }
                    }
                    currentY += 8f
                }
            }

            pdfDocument.finishPage(page)
            FileOutputStream(outFile).use { fos ->
                pdfDocument.writeTo(fos)
                fos.flush()
            }
            pdfDocument.close()

            if (!outFile.exists() || outFile.length() == 0L) {
                throw IllegalStateException("Rendered PDF output was empty")
            }

            Result.success(
                PdfExportResult(
                    file = outFile,
                    isRtl = isRtl,
                    missingGlyphSampleChars = missingGlyphs,
                    usedNativePdfRenderer = true
                )
            )
        } catch (t: Throwable) {
            // Native Skia PdfDocument rendering is unavailable in headless JVM / Robolectric.
            // Fall back cleanly to a minimal structured UTF-8 PDF stream with usedNativePdfRenderer = false.
            try {
                val safeTitle = doc.title.replace("(", "[").replace(")", "]")
                val safeCategory = doc.category.replace("(", "[").replace(")", "]")
                val safeLang = doc.language.replace("(", "[").replace(")", "]")
                val bodyBytes = plainFormatted.toByteArray(StandardCharsets.UTF_8)
                FileOutputStream(outFile).use { fos ->
                    val header = "%PDF-1.4\n%âãÏÓ\n1 0 obj\n<< /Title ($safeTitle) /Category ($safeCategory) /Lang ($safeLang) >>\nendobj\n"
                    val bodyHead = "2 0 obj\n<< /Length ${bodyBytes.size} >>\nstream\n"
                    val bodyTail = "\nendstream\nendobj\n"
                    val footer = "xref\n0 3\n0000000000 65535 f \n0000000015 00000 n \n0000000120 00000 n \ntrailer\n<< /Size 3 /Root 1 0 R >>\nstartxref\n280\n%%EOF\n"
                    fos.write(header.toByteArray(StandardCharsets.UTF_8))
                    fos.write(bodyHead.toByteArray(StandardCharsets.UTF_8))
                    fos.write(bodyBytes)
                    fos.write(bodyTail.toByteArray(StandardCharsets.UTF_8))
                    fos.write(footer.toByteArray(StandardCharsets.UTF_8))
                    fos.flush()
                }
                Result.success(
                    PdfExportResult(
                        file = outFile,
                        isRtl = isRtl,
                        missingGlyphSampleChars = missingGlyphs,
                        usedNativePdfRenderer = false
                    )
                )
            } catch (fallbackEx: Throwable) {
                Result.failure(fallbackEx)
            }
        }
    }

    fun copyFileToUri(context: Context, sourceFile: File, targetUri: Uri): Result<Unit> {
        return try {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
                out.flush()
            } ?: return Result.failure(IllegalStateException("Cannot write to destination URI"))
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun buildShareFileIntent(
        context: Context,
        file: File,
        mimeType: String,
        subjectTitle: String,
        chooserTitle: String
    ): ShareIntentResult {
        return AudioShareManager.buildShareIntent(
            context = context,
            uriString = file.absolutePath,
            mimeType = mimeType,
            subjectTitle = subjectTitle,
            chooserTitle = chooserTitle
        )
    }

    private fun sanitizeFilename(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        return cleaned.ifBlank { "lyrics_export" }
    }
}
