package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.ui.script.ScriptImportExportUtil
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocxImportUnitTest {

    private fun buildZipBytes(entries: List<Pair<String, ByteArray>>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, bytes) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun wrapDocumentXml(bodyXml: String): ByteArray {
        val xml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
            "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">\n" +
            "  <w:body>\n" +
            bodyXml + "\n" +
            "  </w:body>\n" +
            "</w:document>"
        return xml.toByteArray(StandardCharsets.UTF_8)
    }

    @Test
    fun `valid docx imports multiple paragraphs and multiple text runs cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val docXml = wrapDocumentXml(
            """
            <w:p>
              <w:r><w:t>Hello </w:t></w:r>
              <w:r><w:t xml:space="preserve">Creators!</w:t></w:r>
            </w:p>
            <w:p>
              <w:r><w:t>বাংলা স্ক্রিপ্ট পরীক্ষা</w:t></w:r>
              <w:r><w:br/></w:r>
              <w:r><w:t>Second line after break</w:t></w:r>
            </w:p>
            <w:p>
              <w:r><w:tab/><w:t>Indented final paragraph</w:t></w:r>
            </w:p>
            """.trimIndent()
        )
        val docxBytes = buildZipBytes(
            listOf(
                "[Content_Types].xml" to "<Types/>".toByteArray(),
                "word/document.xml" to docXml
            )
        )

        val tempFile = File.createTempFile("valid_script", ".docx", context.cacheDir).apply {
            writeBytes(docxBytes)
            deleteOnExit()
        }

        val detailed = ScriptImportExportUtil.importFileDetailed(context, Uri.fromFile(tempFile), "my_video_script.docx")
        assertTrue("Expected Success but got: $detailed", detailed is ScriptImportExportUtil.ImportResult.Success)
        val entity = (detailed as ScriptImportExportUtil.ImportResult.Success).script
        assertEquals("my_video_script", entity.title)
        assertEquals("bn", entity.language)
        assertEquals(
            "Hello Creators!\nবাংলা স্ক্রিপ্ট পরীক্ষা\nSecond line after break\n\tIndented final paragraph",
            entity.content
        )
        tempFile.delete()
    }

    @Test
    fun `empty docx fails gracefully without saving garbage`() {
        val docxBytes = buildZipBytes(
            listOf("word/document.xml" to wrapDocumentXml("<w:p><w:r><w:t>   </w:t></w:r></w:p>"))
        )
        val result = ScriptImportExportUtil.parseDocxStream(ByteArrayInputStream(docxBytes))
        assertTrue(result is ScriptImportExportUtil.DocxParseResult.Failure)
        assertEquals(
            ScriptImportExportUtil.DocxError.EMPTY_DOCUMENT,
            (result as ScriptImportExportUtil.DocxParseResult.Failure).error
        )
    }

    @Test
    fun `missing word document xml fails gracefully`() {
        val docxBytes = buildZipBytes(
            listOf("[Content_Types].xml" to "<Types/>".toByteArray())
        )
        val result = ScriptImportExportUtil.parseDocxStream(ByteArrayInputStream(docxBytes))
        assertTrue(result is ScriptImportExportUtil.DocxParseResult.Failure)
        assertEquals(
            ScriptImportExportUtil.DocxError.MISSING_DOCUMENT_XML,
            (result as ScriptImportExportUtil.DocxParseResult.Failure).error
        )
    }

    @Test
    fun `malformed xml inside word document xml fails cleanly`() {
        val badXml = "<w:document><w:body><w:p><w:r><w:t>Unclosed".toByteArray(StandardCharsets.UTF_8)
        val docxBytes = buildZipBytes(listOf("word/document.xml" to badXml))
        val result = ScriptImportExportUtil.parseDocxStream(ByteArrayInputStream(docxBytes))
        assertTrue(result is ScriptImportExportUtil.DocxParseResult.Failure)
        assertEquals(
            ScriptImportExportUtil.DocxError.MALFORMED_XML,
            (result as ScriptImportExportUtil.DocxParseResult.Failure).error
        )
    }

    @Test
    fun `encrypted ole2 or ooxml encrypted package is rejected cleanly`() {
        val oleHeader = byteArrayOf(
            0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
            0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte(),
            0x00, 0x01
        )
        val oleResult = ScriptImportExportUtil.parseDocxStream(ByteArrayInputStream(oleHeader))
        assertTrue(oleResult is ScriptImportExportUtil.DocxParseResult.Failure)
        assertEquals(
            ScriptImportExportUtil.DocxError.ENCRYPTED_OR_UNSUPPORTED,
            (oleResult as ScriptImportExportUtil.DocxParseResult.Failure).error
        )

        val zipEncrypted = buildZipBytes(
            listOf(
                "EncryptionInfo" to byteArrayOf(1, 2, 3),
                "EncryptedPackage" to byteArrayOf(4, 5, 6)
            )
        )
        val zipEncryptedResult = ScriptImportExportUtil.parseDocxStream(ByteArrayInputStream(zipEncrypted))
        assertTrue(zipEncryptedResult is ScriptImportExportUtil.DocxParseResult.Failure)
        assertEquals(
            ScriptImportExportUtil.DocxError.ENCRYPTED_OR_UNSUPPORTED,
            (zipEncryptedResult as ScriptImportExportUtil.DocxParseResult.Failure).error
        )
    }

    @Test
    fun `oversized archive entry and excessive entry count trigger zip bomb protection`() {
        val oversizedPayload = ByteArray(ScriptImportExportUtil.MAX_SINGLE_ENTRY_BYTES + 1024) { 'A'.code.toByte() }
        val oversizedZip = buildZipBytes(listOf("word/document.xml" to oversizedPayload))
        val oversizedResult = ScriptImportExportUtil.parseDocxStream(ByteArrayInputStream(oversizedZip))
        assertTrue(oversizedResult is ScriptImportExportUtil.DocxParseResult.Failure)
        assertEquals(
            ScriptImportExportUtil.DocxError.ARCHIVE_LIMIT_EXCEEDED,
            (oversizedResult as ScriptImportExportUtil.DocxParseResult.Failure).error
        )

        val manyEntries = (1..(ScriptImportExportUtil.MAX_ZIP_ENTRY_COUNT + 2)).map { idx ->
            "extra/file_$idx.xml" to "<x/>".toByteArray()
        }
        val manyEntryZip = buildZipBytes(manyEntries)
        val manyResult = ScriptImportExportUtil.parseDocxStream(ByteArrayInputStream(manyEntryZip))
        assertTrue(manyResult is ScriptImportExportUtil.DocxParseResult.Failure)
        assertEquals(
            ScriptImportExportUtil.DocxError.ARCHIVE_LIMIT_EXCEEDED,
            (manyResult as ScriptImportExportUtil.DocxParseResult.Failure).error
        )
    }

    @Test
    fun `unsafe path traversal entries and invalid non-zip payloads are rejected`() {
        assertTrue(ScriptImportExportUtil.isUnsafeZipEntryName("../evil.xml"))
        assertTrue(ScriptImportExportUtil.isUnsafeZipEntryName("word/../../evil.xml"))
        assertTrue(ScriptImportExportUtil.isUnsafeZipEntryName("/abs/path.xml"))
        assertTrue(ScriptImportExportUtil.isUnsafeZipEntryName("word\\document.xml"))
        assertFalse(ScriptImportExportUtil.isUnsafeZipEntryName("word/document.xml"))

        val traversalZip = buildZipBytes(listOf("../evil.xml" to "<x/>".toByteArray()))
        val traversalResult = ScriptImportExportUtil.parseDocxStream(ByteArrayInputStream(traversalZip))
        assertTrue(traversalResult is ScriptImportExportUtil.DocxParseResult.Failure)
        assertEquals(
            ScriptImportExportUtil.DocxError.UNSAFE_ENTRY_PATH,
            (traversalResult as ScriptImportExportUtil.DocxParseResult.Failure).error
        )

        val notAZip = "Plain text pretending to be docx".toByteArray(StandardCharsets.UTF_8)
        val invalidZipResult = ScriptImportExportUtil.parseDocxStream(ByteArrayInputStream(notAZip))
        assertTrue(invalidZipResult is ScriptImportExportUtil.DocxParseResult.Failure)
        assertEquals(
            ScriptImportExportUtil.DocxError.INVALID_ZIP,
            (invalidZipResult as ScriptImportExportUtil.DocxParseResult.Failure).error
        )
    }
}
