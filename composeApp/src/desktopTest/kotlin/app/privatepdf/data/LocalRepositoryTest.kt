@file:OptIn(kotlin.time.ExperimentalTime::class)

package app.privatepdf.data

import java.io.ByteArrayOutputStream
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.time.Instant
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font

class LocalRepositoryTest {
    @Test
    fun repositoryPersistsLibraryAndPerformsOperations() = runTest {
        val root = Files.createTempDirectory("pwarpdf-repository")
        try {
            val repository = LocalPdfRepository(
                engine = DesktopPdfEngine(),
                rootDirectory = root.toString().toPath(),
            )
            val first = repository.importDocumentBytes(createPdf("Searchable secret"), "First document")
            val second = repository.importDocumentBytes(createPdf("Second file"), "Second.pdf")

            assertEquals("First document.pdf", first.name)
            assertEquals(2, repository.observeDocuments().first().size)
            assertEquals(first.id, repository.search("searchable").single().document.id)
            assertTrue(repository.search("s").isEmpty())

            val folder = repository.createFolder("Private")
            repository.moveToFolder(first.id, folder.id)
            repository.setFavorite(first.id, true)
            repository.renameDocument(first.id, "Renamed")
            val updated = repository.getDocument(first.id)!!
            assertEquals(folder.id, updated.folderId)
            assertTrue(updated.isFavorite)
            assertEquals("Renamed.pdf", updated.name)

            val merged = repository.mergeDocuments(listOf(first.id, second.id), "Merged")
            assertEquals(2, merged.pageCount)
            val splits = repository.splitDocument(
                merged.id,
                listOf(0..0, 1..1),
                listOf("One", "Two"),
            )
            assertEquals(listOf(1, 1), splits.map { it.pageCount })
            assertFailsWith<IllegalArgumentException> {
                repository.splitDocument(merged.id, listOf(0..4), listOf("Invalid"))
            }

            val organized = repository.organizeDocument(
                merged.id,
                pageOrder = listOf(1, 0),
                rotations = mapOf(1 to 90),
                outputName = "Organized",
            )
            assertEquals(2, organized.pageCount)
            val compressed = repository.compressDocument(first.id, app.privatepdf.data.model.CompressQuality.LOW)
            assertEquals(1, compressed.pageCount)
            val protected = repository.protectDocument(
                first.id,
                app.privatepdf.data.model.ProtectionOptions("user", "owner"),
            )
            assertTrue(protected.isProtected)
            assertEquals(1, protected.pageCount)

            val exported = root.resolve("export.pdf")
            repository.exportDocument(first.id, exported.toString())
            assertTrue(Files.exists(exported))

            val reloaded = LocalPdfRepository(
                engine = DesktopPdfEngine(),
                rootDirectory = root.toString().toPath(),
            )
            assertNotNull(reloaded.getDocument(first.id))
            assertEquals("Private", reloaded.observeFolders().first().single().name)

            repository.deleteFolder(folder.id)
            assertNull(repository.getDocument(first.id)?.folderId)
            repository.deleteDocument(second.id)
            assertNull(repository.getDocument(second.id))
            assertFalse(Files.exists(java.io.File(second.path).toPath()))
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun settingsPersistAndResetDailyConversionLimit() = runTest {
        val root = Files.createTempDirectory("pwarpdf-settings")
        try {
            val path = root.resolve("settings.json").toString().toPath()
            val settings = LocalSettingsRepository(path)
            val dayOne = Instant.parse("2026-01-01T12:00:00Z")
            val dayTwo = Instant.parse("2026-01-02T12:00:00Z")

            assertTrue(settings.canConvert(dayOne))
            assertEquals(2, settings.recordConversion(dayOne))
            assertEquals(1, settings.recordConversion(dayOne))
            assertEquals(0, settings.recordConversion(dayOne))
            assertFalse(settings.canConvert(dayOne))
            settings.setProUnlocked(true)
            assertTrue(settings.canConvert(dayOne))
            settings.setProUnlocked(false)
            assertFalse(settings.canConvert(dayOne))
            assertTrue(settings.canConvert(dayTwo))

            settings.update {
                it.copy(
                    themeMode = ThemeMode.DARK,
                    documentLayout = DocumentLayout.GRID,
                    onboardingComplete = true,
                )
            }
            settings.setProUnlocked(true)

            val reloaded = LocalSettingsRepository(path)
            val restored = reloaded.observeSettings().first()
            assertEquals(ThemeMode.DARK, restored.themeMode)
            assertEquals(DocumentLayout.GRID, restored.documentLayout)
            assertTrue(restored.onboardingComplete)
            assertTrue(restored.proUnlocked)
            assertTrue(reloaded.canConvert(dayOne))
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    private fun createPdf(text: String): ByteArray {
        PDDocument().use { document ->
            val page = PDPage()
            document.addPage(page)
            PDPageContentStream(document, page).use { content ->
                content.beginText()
                content.setFont(PDType1Font.HELVETICA, 18f)
                content.newLineAtOffset(72f, 720f)
                content.showText(text)
                content.endText()
            }
            val output = ByteArrayOutputStream()
            document.save(output)
            return output.toByteArray()
        }
    }
}
