package app.privatepdf.data

import app.privatepdf.data.model.CompressQuality
import app.privatepdf.data.model.ConversionFormat
import app.privatepdf.data.model.ImageInput
import app.privatepdf.data.model.PageText
import app.privatepdf.data.model.ProtectionOptions
import app.privatepdf.data.model.RedactionBox
import app.privatepdf.data.model.SignatureMark
import app.privatepdf.data.model.SignaturePoint
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.apache.pdfbox.text.PDFTextStripper

class DesktopPdfEngineTest {
    private val engine = DesktopPdfEngine()

    @Test
    fun mergeSplitAndOrganizePreserveRealPages() = runTest {
        val first = createPdf(listOf("Alpha one", "Alpha two"))
        val second = createPdf(listOf("Beta one"))

        assertEquals(2, engine.inspect(first).pageCount)
        val merged = engine.merge(listOf(first, second))
        assertEquals(3, engine.inspect(merged).pageCount)
        assertEquals(
            listOf("Alpha one", "Alpha two", "Beta one"),
            engine.extractText(merged).map { it.text },
        )

        val splits = engine.split(merged, listOf(0..0, 1..2))
        assertEquals(listOf(1, 2), splits.map { engine.inspect(it).pageCount })
        assertEquals("Alpha one", engine.extractText(splits[0]).single().text)

        val organized = engine.organize(
            merged,
            pageOrder = listOf(2, 0, 1),
            rotations = mapOf(2 to 90, 0 to -90),
        )
        assertEquals(
            listOf("Beta one", "Alpha one", "Alpha two"),
            engine.extractText(organized).map { it.text },
        )
        PDDocument.load(ByteArrayInputStream(organized)).use { document ->
            assertEquals(90, document.getPage(0).rotation)
            assertEquals(270, document.getPage(1).rotation)
        }

        val deleted = engine.organize(merged, pageOrder = listOf(2, 0))
        assertEquals(
            listOf("Beta one", "Alpha one"),
            engine.extractText(deleted).map { it.text },
        )
        assertFailsWith<IllegalArgumentException> {
            engine.organize(merged, listOf(0, 0, 1))
        }
        assertFailsWith<IllegalArgumentException> {
            engine.organize(merged, emptyList())
        }
    }

    @Test
    fun protectionEnforcesPasswords() = runTest {
        val original = createPdf(listOf("Sensitive contents"))
        val protected = engine.protect(
            original,
            ProtectionOptions(
                userPassword = "reader-secret",
                ownerPassword = "owner-secret",
                allowPrinting = false,
                allowCopying = false,
            ),
        )

        assertTrue(engine.inspect(protected).isProtected)
        assertEquals(1, engine.inspect(protected, "reader-secret").pageCount)
        assertFailsWith<InvalidPasswordException> {
            engine.extractText(protected, "wrong")
        }
        assertEquals(
            "Sensitive contents",
            engine.extractText(protected, "reader-secret").single().text,
        )
    }

    @Test
    fun signingDrawsAndFormFillUpdatesFields() = runTest {
        val original = createPdf(listOf("Signature page"), withForm = true)
        assertEquals(listOf("customer"), engine.formFields(original).map { it.name })
        val signed = engine.sign(
            original,
            signatures = listOf(
                SignatureMark(
                    pageIndex = 0,
                    strokes = listOf(
                        listOf(
                            SignaturePoint(0.2f, 0.7f),
                            SignaturePoint(0.3f, 0.6f),
                            SignaturePoint(0.4f, 0.7f),
                        ),
                    ),
                ),
            ),
            formValues = mapOf("customer" to "Ada Lovelace"),
        )

        PDDocument.load(ByteArrayInputStream(signed)).use { document ->
            val field = document.documentCatalog.acroForm.getField("customer") as PDTextField
            assertEquals("Ada Lovelace", field.value)
        }
        assertEquals("Ada Lovelace", engine.formFields(signed).single().value)
        assertTrue(engine.renderPage(signed, 0).isNotEmpty())
        assertFailsWith<IllegalArgumentException> {
            engine.sign(original, emptyList(), mapOf("missing" to "value"))
        }
    }

    @Test
    fun redactionPermanentlyRemovesCoveredPageText() = runTest {
        val original = createPdf(listOf("TOP-SECRET-TOKEN", "Public page"))
        val redacted = engine.redact(
            original,
            listOf(RedactionBox(pageIndex = 0, x = 0f, y = 0f, width = 1f, height = 1f)),
        )

        val pages = engine.extractText(redacted)
        assertTrue(pages[0].text.isBlank())
        assertEquals("Public page", pages[1].text)
        assertFalse(engine.extractText(redacted).joinToString { it.text }.contains("TOP-SECRET"))
        assertEquals(2, engine.inspect(redacted).pageCount)
    }

    @Test
    fun conversionCompressionAndImageImportProduceValidFiles() = runTest {
        val original = createPdf(listOf("Convertable text", "Second page"))
        val pngs = engine.convert(original, ConversionFormat.PNG)
        assertEquals(2, pngs.size)
        assertTrue(pngs.all { it.bytes.copyOfRange(1, 4).decodeToString() == "PNG" })

        val word = engine.convert(original, ConversionFormat.WORD).single()
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(word.bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes().decodeToString()
            }
        }
        assertTrue(entries.getValue("word/document.xml").contains("Convertable text"))
        assertTrue(entries.containsKey("[Content_Types].xml"))

        val imported = engine.imagesToPdf(
            listOf(ImageInput("page.png", pngs.first().bytes)),
        )
        assertEquals(1, engine.inspect(imported).pageCount)
        val recognized = engine.extractText(imported).single().text
        assertTrue(recognized.contains("Convertable", ignoreCase = true), "OCR output: $recognized")

        val compressed = engine.compress(original, CompressQuality.MEDIUM)
        assertEquals(2, engine.inspect(compressed).pageCount)
        assertTrue(compressed.isNotEmpty())
    }

    @Test
    fun wordWriterCreatesValidStoredZipWithEscapedOrderedPages() {
        val word = createWordDocument(
            listOf(
                PageText(pageIndex = 5, text = "Second <&\"'>"),
                PageText(pageIndex = 2, text = "First & <tag>"),
            ),
        )
        val entries = mutableMapOf<String, Pair<Int, String>>()
        ZipInputStream(ByteArrayInputStream(word)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = entry.method to zip.readBytes().decodeToString()
            }
        }

        assertEquals(setOf("[Content_Types].xml", "_rels/.rels", "word/document.xml"), entries.keys)
        assertTrue(entries.values.all { it.first == ZipEntry.STORED })
        val xml = entries.getValue("word/document.xml").second
        assertTrue(xml.contains("First &amp; &lt;tag&gt;"))
        assertTrue(xml.contains("Second &lt;&amp;&quot;&apos;&gt;"))
        assertTrue(xml.indexOf("First") < xml.indexOf("Second"))
        assertEquals(1, Regex("<w:br w:type=\"page\"/>").findAll(xml).count())
    }

    private fun createPdf(lines: List<String>, withForm: Boolean = false): ByteArray {
        PDDocument().use { document ->
            lines.forEach { line ->
                val page = PDPage()
                document.addPage(page)
                PDPageContentStream(document, page).use { content ->
                    content.beginText()
                    content.setFont(PDType1Font.HELVETICA, 18f)
                    content.newLineAtOffset(72f, 720f)
                    content.showText(line)
                    content.endText()
                }
            }
            if (withForm) {
                val form = PDAcroForm(document)
                document.documentCatalog.acroForm = form
                val field = PDTextField(form)
                field.partialName = "customer"
                form.fields.add(field)
            }
            val output = ByteArrayOutputStream()
            document.save(output)
            return output.toByteArray()
        }
    }
}
