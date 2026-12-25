package app.privatepdf.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.ImageInput
import java.awt.Desktop
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer

private class DesktopPlatformActions : PlatformActions {
    override suspend fun pickDocuments(): List<ImportedFile> = withContext(Dispatchers.IO) {
        chooseFiles("PDF documents", "pdf")?.map { file ->
            ImportedFile(file.name, file.readBytes())
        }.orEmpty()
    }

    override suspend fun pickImages(): List<ImportedFile> = withContext(Dispatchers.IO) {
        chooseFiles("PNG and JPEG images", "png", "jpg", "jpeg")?.map { file ->
            ImportedFile(file.name, file.readBytes())
        }.orEmpty()
    }

    override suspend fun scanDocuments(): List<ImageInput> = pickImages().map {
        ImageInput(it.name, it.bytes)
    }

    override suspend fun exportFile(file: ConvertedFile): ExportResult = withContext(Dispatchers.IO) {
        val chooser = JFileChooser()
        chooser.dialogTitle = "Export file"
        chooser.selectedFile = File(file.name)
        if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return@withContext ExportResult.CANCELLED
        chooser.selectedFile.writeBytes(file.bytes)
        ExportResult.SAVED
    }

    override suspend fun shareFile(file: ConvertedFile): ExportResult = withContext(Dispatchers.IO) {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            val directory = platformAppPaths().cacheDirectory / "shared"
            FileSystem.SYSTEM.createDirectories(directory)
            val path = directory / file.name
            FileSystem.SYSTEM.sink(path).buffer().use { it.write(file.bytes) }
            Desktop.getDesktop().open(File(path.toString()))
            ExportResult.SHARED
        } else {
            exportFile(file)
        }
    }

    override suspend fun purchasePro(): PurchaseResult = PurchaseResult.Error(
        "Pro purchases are available in the iOS and Android apps",
    )

    override suspend fun restorePurchases(): Boolean = false

    override suspend fun openUrl(url: String) = withContext(Dispatchers.IO) {
        require(url.startsWith("https://") || url.startsWith("mailto:")) { "Unsupported link" }
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(java.net.URI(url))
        }
    }

    private fun chooseFiles(description: String, vararg extensions: String): Array<File>? {
        val chooser = JFileChooser()
        chooser.dialogTitle = "Choose files"
        chooser.isMultiSelectionEnabled = true
        chooser.fileFilter = FileNameExtensionFilter(description, *extensions)
        if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) return null
        return chooser.selectedFiles
    }
}

actual val currentPlatform: AppPlatform = AppPlatform.DESKTOP

actual fun platformAppPaths(): AppPaths {
    val root = System.getProperty("user.home").toPath() / ".pwarpdf"
    return AppPaths(root, root / "cache")
}

@Composable
actual fun rememberPlatformActions(): PlatformActions = remember { DesktopPlatformActions() }

@Composable
actual fun rememberAppDependencies(): AppDependencies {
    val actions = rememberPlatformActions()
    return remember(actions) { createAppDependencies(actions) }
}
