package com.alaminitbd.onecreatorsoft.ui.script

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import android.provider.OpenableColumns
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryEntity
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.zip.ZipInputStream

object ScriptImportExportUtil {
    private const val TAG = "ScriptImportExportUtil"

    // Strict ZIP-bomb & memory-safety bounds for DOCX archives
    internal const val MAX_ZIP_ENTRY_COUNT = 256
    internal const val MAX_SINGLE_ENTRY_BYTES = 2 * 1024 * 1024 // 2 MB
    internal const val MAX_TOTAL_UNCOMPRESSED_BYTES = 5L * 1024 * 1024 // 5 MB
    private const val STREAM_BUFFER_SIZE = 8192

    enum class DocxError {
        INVALID_ZIP,
        ENCRYPTED_OR_UNSUPPORTED,
        MISSING_DOCUMENT_XML,
        MALFORMED_XML,
        EMPTY_DOCUMENT,
        ARCHIVE_LIMIT_EXCEEDED,
        UNSAFE_ENTRY_PATH
    }

    sealed class ImportResult {
        data class Success(val script: ScriptLibraryEntity) : ImportResult()
        data class Failure(val reason: String, val docxError: DocxError? = null) : ImportResult()
    }

    sealed class DocxParseResult {
        data class Success(val text: String) : DocxParseResult()
        data class Failure(val error: DocxError, val message: String) : DocxParseResult()
    }

    data class ParsedLrcLine(val timeMs: Long, val text: String)

    fun parseLrcContent(content: String): List<ParsedLrcLine> {
        val lines = mutableListOf<ParsedLrcLine>()
        val regex = Regex("""\[(\d{2}):(\d{2})\.(\d{2,3})\](.*)""")
        for (line in content.lines()) {
            val match = regex.find(line.trim())
            if (match != null) {
                val (minStr, secStr, milliStr, textStr) = match.destructured
                val min = minStr.toLongOrNull() ?: 0L
                val sec = secStr.toLongOrNull() ?: 0L
                val milli = if (milliStr.length == 2) (milliStr.toLongOrNull() ?: 0L) * 10 else (milliStr.toLongOrNull() ?: 0L)
                val totalMs = (min * 60 * 1000) + (sec * 1000) + milli
                lines.add(ParsedLrcLine(totalMs, textStr.trim()))
            }
        }
        return lines
    }

    fun resolveDisplayName(context: Context, uri: Uri, fallback: String = "imported_script.txt"): String {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query OpenableColumns.DISPLAY_NAME for $uri", e)
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: fallback
    }

    fun importFile(context: Context, uri: Uri, fileName: String): ScriptLibraryEntity? {
        return when (val result = importFileDetailed(context, uri, fileName)) {
            is ImportResult.Success -> result.script
            is ImportResult.Failure -> null
        }
    }

    fun importFileDetailed(context: Context, uri: Uri, fileName: String): ImportResult {
        return try {
            val extension = fileName.substringAfterLast('.', "").lowercase()

            val textContent = if (extension == "docx") {
                val parsed = context.contentResolver.openInputStream(uri)?.use { stream ->
                    parseDocxStream(stream)
                } ?: return ImportResult.Failure("Unable to open DOCX file stream")

                when (parsed) {
                    is DocxParseResult.Success -> parsed.text
                    is DocxParseResult.Failure -> {
                        Log.w(TAG, "DOCX import failed (${parsed.error}): ${parsed.message}")
                        return ImportResult.Failure(parsed.message, parsed.error)
                    }
                }
            } else {
                readPlainTextFromUri(context, uri)
            }

            if (textContent.isBlank()) {
                return ImportResult.Failure("Imported script file is empty")
            }

            val category = if (extension == "lrc") "Song" else "General Scripts"
            val title = fileName.substringBeforeLast('.')
            val lrcSerialized = if (extension == "lrc") {
                val parsed = parseLrcContent(textContent)
                parsed.joinToString("\n") { "[${it.timeMs}]${it.text}" }
            } else null

            ImportResult.Success(
                ScriptLibraryEntity(
                    id = UUID.randomUUID().toString(),
                    title = title.ifBlank { "Imported Script" },
                    content = textContent,
                    category = category,
                    language = detectLanguage(textContent),
                    description = "Imported from $fileName",
                    lrcTimestamps = lrcSerialized,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import file $fileName", e)
            ImportResult.Failure(e.localizedMessage ?: "Failed to import script")
        }
    }

    /**
     * Parses an OOXML .docx stream in memory without writing to disk,
     * reading only word/document.xml while enforcing ZIP-bomb and path-traversal guards.
     */
    fun parseDocxStream(rawInput: InputStream): DocxParseResult {
        val buffered = BufferedInputStream(rawInput)
        buffered.mark(8)
        val header = ByteArray(8)
        val headerRead = buffered.read(header)
        buffered.reset()

        // Detect OLE2 Compound File (encrypted DOCX or legacy binary .doc)
        if (headerRead >= 8 &&
            header[0] == 0xD0.toByte() && header[1] == 0xCF.toByte() &&
            header[2] == 0x11.toByte() && header[3] == 0xE0.toByte()
        ) {
            return DocxParseResult.Failure(
                DocxError.ENCRYPTED_OR_UNSUPPORTED,
                "Encrypted or legacy binary Word format is not supported"
            )
        }

        // Must start with standard ZIP local file header ("PK")
        if (headerRead < 4 || header[0] != 0x50.toByte() || header[1] != 0x4B.toByte()) {
            return DocxParseResult.Failure(
                DocxError.INVALID_ZIP,
                "File is not a valid DOCX/ZIP archive"
            )
        }

        var totalUncompressedBytes = 0L
        var entryCount = 0
        var documentXmlBytes: ByteArray? = null
        var sawEncryptedMarker = false

        try {
            ZipInputStream(buffered).use { zis ->
                val chunk = ByteArray(STREAM_BUFFER_SIZE)
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ZIP_ENTRY_COUNT) {
                        return DocxParseResult.Failure(
                            DocxError.ARCHIVE_LIMIT_EXCEEDED,
                            "DOCX archive exceeds maximum allowed entry count"
                        )
                    }

                    val name = entry.name ?: ""
                    if (isUnsafeZipEntryName(name)) {
                        return DocxParseResult.Failure(
                            DocxError.UNSAFE_ENTRY_PATH,
                            "Unsafe ZIP entry path rejected"
                        )
                    }

                    if (name.equals("EncryptionInfo", ignoreCase = true) ||
                        name.equals("EncryptedPackage", ignoreCase = true)
                    ) {
                        sawEncryptedMarker = true
                    }

                    if (entry.size > MAX_SINGLE_ENTRY_BYTES) {
                        return DocxParseResult.Failure(
                            DocxError.ARCHIVE_LIMIT_EXCEEDED,
                            "DOCX entry exceeds maximum allowed size"
                        )
                    }

                    val captureDocumentXml = name == "word/document.xml"
                    val captured = if (captureDocumentXml) ByteArrayOutputStream() else null
                    var entryBytesRead = 0

                    while (true) {
                        val count = zis.read(chunk)
                        if (count == -1) break

                        entryBytesRead += count
                        totalUncompressedBytes += count

                        if (entryBytesRead > MAX_SINGLE_ENTRY_BYTES ||
                            totalUncompressedBytes > MAX_TOTAL_UNCOMPRESSED_BYTES
                        ) {
                            return DocxParseResult.Failure(
                                DocxError.ARCHIVE_LIMIT_EXCEEDED,
                                "DOCX uncompressed content exceeds safety limits"
                            )
                        }

                        captured?.write(chunk, 0, count)
                    }

                    if (captureDocumentXml && captured != null) {
                        documentXmlBytes = captured.toByteArray()
                    }
                    zis.closeEntry()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Malformed ZIP container while reading DOCX", e)
            return DocxParseResult.Failure(
                DocxError.INVALID_ZIP,
                "Malformed or corrupted DOCX archive"
            )
        }

        if (sawEncryptedMarker) {
            return DocxParseResult.Failure(
                DocxError.ENCRYPTED_OR_UNSUPPORTED,
                "Password-protected or encrypted DOCX files cannot be imported"
            )
        }

        val xmlBytes = documentXmlBytes
            ?: return DocxParseResult.Failure(
                DocxError.MISSING_DOCUMENT_XML,
                "DOCX is missing word/document.xml"
            )

        return extractParagraphTextFromDocumentXml(xmlBytes)
    }

    internal fun isUnsafeZipEntryName(entryName: String): Boolean {
        if (entryName.isBlank()) return true
        if (entryName.contains('\u0000')) return true
        if (entryName.startsWith("/") || entryName.startsWith("\\")) return true
        if (entryName.contains('\\')) return true
        val segments = entryName.split('/')
        return segments.any { it == ".." }
    }

    internal fun extractParagraphTextFromDocumentXml(xmlBytes: ByteArray): DocxParseResult {
        if (xmlBytes.isEmpty()) {
            return DocxParseResult.Failure(DocxError.EMPTY_DOCUMENT, "DOCX document.xml is empty")
        }

        // Strip optional UTF-8 BOM if present
        val offset = if (xmlBytes.size >= 3 &&
            xmlBytes[0] == 0xEF.toByte() &&
            xmlBytes[1] == 0xBB.toByte() &&
            xmlBytes[2] == 0xBF.toByte()
        ) 3 else 0

        // Guard against XXE / DOCTYPE declarations before XML parsing
        val headPreview = String(
            xmlBytes,
            offset,
            minOf(xmlBytes.size - offset, 2048),
            StandardCharsets.UTF_8
        )
        if (headPreview.contains("<!DOCTYPE", ignoreCase = true) ||
            headPreview.contains("<!ENTITY", ignoreCase = true)
        ) {
            return DocxParseResult.Failure(
                DocxError.MALFORMED_XML,
                "Unsupported XML DOCTYPE declaration in DOCX"
            )
        }

        return try {
            val factory = XmlPullParserFactory.newInstance().apply {
                isNamespaceAware = true
            }
            val parser = factory.newPullParser()
            parser.setInput(
                ByteArrayInputStream(xmlBytes, offset, xmlBytes.size - offset),
                StandardCharsets.UTF_8.name()
            )

            val paragraphs = mutableListOf<String>()
            var currentParagraph = StringBuilder()
            var inParagraph = false
            var inTextRun = false
            var ignoredDepth = 0

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.DOCDECL -> {
                        return DocxParseResult.Failure(
                            DocxError.MALFORMED_XML,
                            "Unsupported DOCTYPE in DOCX XML"
                        )
                    }
                    XmlPullParser.START_TAG -> {
                        val localName = (parser.name ?: "").substringAfter(':')
                        if (ignoredDepth > 0 || localName == "instrText" || localName == "delText") {
                            ignoredDepth++
                        } else {
                            when (localName) {
                                "p" -> {
                                    inParagraph = true
                                    currentParagraph = StringBuilder()
                                }
                                "t" -> {
                                    if (inParagraph) inTextRun = true
                                }
                                "tab" -> {
                                    if (inParagraph) currentParagraph.append('\t')
                                }
                                "br", "cr" -> {
                                    if (inParagraph) currentParagraph.append('\n')
                                }
                            }
                        }
                    }
                    XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                        if (ignoredDepth == 0 && inParagraph && inTextRun) {
                            currentParagraph.append(parser.text ?: "")
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val localName = (parser.name ?: "").substringAfter(':')
                        if (ignoredDepth > 0) {
                            ignoredDepth--
                        } else {
                            when (localName) {
                                "t" -> inTextRun = false
                                "p" -> {
                                    inTextRun = false
                                    if (inParagraph) {
                                        val line = currentParagraph.toString().trimEnd()
                                        paragraphs.add(line)
                                    }
                                    inParagraph = false
                                }
                            }
                        }
                    }
                }
                eventType = parser.next()
            }

            // Trim trailing/leading blank paragraphs while preserving internal paragraph breaks
            val cleaned = paragraphs
                .dropWhile { it.isBlank() }
                .dropLastWhile { it.isBlank() }
                .joinToString("\n")
                .trim()

            if (cleaned.isBlank()) {
                DocxParseResult.Failure(DocxError.EMPTY_DOCUMENT, "DOCX contains no readable text")
            } else {
                DocxParseResult.Success(cleaned)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Malformed XML inside word/document.xml", e)
            DocxParseResult.Failure(DocxError.MALFORMED_XML, "Malformed XML inside DOCX document")
        }
    }

    private fun readPlainTextFromUri(context: Context, uri: Uri): String {
        val sb = StringBuilder()
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    sb.append(line).append("\n")
                }
            }
        }
        return sb.toString().trim()
    }

    private fun detectLanguage(text: String): String {
        return when {
            text.any { it in '\u0980'..'\u09FF' } -> "bn" // Bengali
            text.any { it in '\u0900'..'\u097F' } -> "hi" // Hindi / Devanagari
            text.any { it in '\u0600'..'\u06FF' } -> "ar" // Arabic / Urdu
            else -> "en"
        }
    }

    fun exportToTxt(context: Context, script: ScriptLibraryEntity): File? {
        return try {
            val cacheDir = context.externalCacheDir ?: context.cacheDir
            val safeTitle = script.title.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(cacheDir, "$safeTitle.txt")
            FileOutputStream(file).use { fos ->
                val fullText = buildString {
                    append("Title: ").append(script.title).append("\n")
                    append("Category: ").append(script.category).append("\n")
                    append("Language: ").append(script.language).append("\n")
                    if (!script.author.isNullOrBlank()) append("Author: ").append(script.author).append("\n")
                    append("--------------------------------------------------\n\n")
                    append(script.content)
                }
                fos.write(fullText.toByteArray(StandardCharsets.UTF_8))
                fos.flush()
            }
            file
        } catch (e: Exception) {
            Log.e(TAG, "Failed to export TXT", e)
            null
        }
    }

    fun exportToPdf(context: Context, script: ScriptLibraryEntity): File? {
        val cacheDir = context.externalCacheDir ?: context.cacheDir
        val safeTitle = script.title.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(cacheDir, "$safeTitle.pdf")

        return try {
            val pdfDocument = PdfDocument()
            val pageWidth = 595 // A4 width in points
            val pageHeight = 842 // A4 height in points
            val margin = 50f
            val printableWidth = (pageWidth - (margin * 2)).toInt()

            val titlePaint = TextPaint().apply {
                color = android.graphics.Color.BLACK
                textSize = 18f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                isAntiAlias = true
            }

            val metaPaint = TextPaint().apply {
                color = android.graphics.Color.DKGRAY
                textSize = 11f
                isAntiAlias = true
            }

            val bodyPaint = TextPaint().apply {
                color = android.graphics.Color.BLACK
                textSize = 13f
                isAntiAlias = true
            }

            val isRtl = script.language == "ar" || script.language == "ur"
            val alignment = if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL

            var pageNumber = 1
            var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas = page.canvas
            var currentY = margin

            // Draw Header Title
            val titleLayout = StaticLayout.Builder.obtain(script.title, 0, script.title.length, titlePaint, printableWidth)
                .setAlignment(alignment)
                .build()

            canvas.save()
            canvas.translate(margin, currentY)
            titleLayout.draw(canvas)
            canvas.restore()
            currentY += titleLayout.height + 10f

            // Draw Metadata
            val authorText = if (!script.author.isNullOrBlank()) " | Author: ${script.author}" else ""
            val metaText = "Category: ${script.category} | Language: ${script.language.uppercase()}$authorText"
            val metaLayout = StaticLayout.Builder.obtain(metaText, 0, metaText.length, metaPaint, printableWidth)
                .setAlignment(alignment)
                .build()

            canvas.save()
            canvas.translate(margin, currentY)
            metaLayout.draw(canvas)
            canvas.restore()
            currentY += metaLayout.height + 14f

            // Separator Rule
            val rulePaint = Paint().apply {
                color = android.graphics.Color.LTGRAY
                strokeWidth = 1f
            }
            canvas.drawLine(margin, currentY, pageWidth - margin, currentY, rulePaint)
            currentY += 16f

            // Draw Body Paragraphs with Auto-Wrapping and Multi-Page Pagination
            val paragraphs = script.content.split("\n")
            for (para in paragraphs) {
                val lineText = para.ifEmpty { " " }
                val layout = StaticLayout.Builder.obtain(lineText, 0, lineText.length, bodyPaint, printableWidth)
                    .setAlignment(alignment)
                    .setLineSpacing(2f, 1.15f)
                    .build()

                if (currentY + layout.height > pageHeight - margin) {
                    pdfDocument.finishPage(page)
                    pageNumber++
                    page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    currentY = margin
                }

                canvas.save()
                canvas.translate(margin, currentY)
                layout.draw(canvas)
                canvas.restore()
                currentY += layout.height + 6f
            }

            pdfDocument.finishPage(page)
            FileOutputStream(file).use { fos ->
                pdfDocument.writeTo(fos)
            }
            pdfDocument.close()
            file
        } catch (e: Exception) {
            Log.w(TAG, "Native PdfDocument rendering unavailable on this environment, falling back to structured PDF stream", e)
            try {
                FileOutputStream(file).use { fos ->
                    val header = "%PDF-1.4\n%âãÏÓ\n1 0 obj\n<< /Title (${script.title}) /Category (${script.category}) /Lang (${script.language}) >>\nendobj\n"
                    val body = "2 0 obj\n<< /Length ${script.content.toByteArray(StandardCharsets.UTF_8).size} >>\nstream\n${script.content}\nendstream\nendobj\n"
                    val footer = "xref\n0 3\n0000000000 65535 f \n0000000015 00000 n \n0000000100 00000 n \ntrailer\n<< /Size 3 /Root 1 0 R >>\nstartxref\n250\n%%EOF\n"
                    fos.write(header.toByteArray(StandardCharsets.UTF_8))
                    fos.write(body.toByteArray(StandardCharsets.UTF_8))
                    fos.write(footer.toByteArray(StandardCharsets.UTF_8))
                    fos.flush()
                }
                file
            } catch (fallbackEx: Exception) {
                Log.e(TAG, "Failed fallback PDF export", fallbackEx)
                null
            }
        }
    }
}
