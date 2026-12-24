@file:OptIn(kotlin.time.ExperimentalTime::class)

package app.privatepdf.data

import androidx.compose.runtime.Composable
import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.ImageInput
import okio.Path

enum class AppPlatform {
    ANDROID,
    IOS,
    DESKTOP,
}

data class ImportedFile(
    val name: String,
    val bytes: ByteArray,
)

data class AppPaths(
    val rootDirectory: Path,
    val cacheDirectory: Path,
)

data class AppDependencies(
    val repository: PdfRepository,
    val settings: SettingsRepository,
    val actions: PlatformActions,
    val platform: AppPlatform,
)

enum class ExportResult {
    SAVED,
    SHARED,
    CANCELLED,
}

sealed interface PurchaseResult {
    data object Success : PurchaseResult
    data object Cancelled : PurchaseResult
    data class Error(val message: String) : PurchaseResult
}

interface PlatformActions {
    suspend fun pickDocuments(): List<ImportedFile>
    suspend fun pickImages(): List<ImportedFile>
    suspend fun scanDocuments(): List<ImageInput>
    suspend fun exportFile(file: ConvertedFile): ExportResult
    suspend fun shareFile(file: ConvertedFile): ExportResult
    suspend fun purchasePro(): PurchaseResult
    suspend fun restorePurchases(): Boolean
    suspend fun openUrl(url: String)
}

expect val currentPlatform: AppPlatform
expect fun platformAppPaths(): AppPaths

@Composable
expect fun rememberPlatformActions(): PlatformActions

fun createAppDependencies(actions: PlatformActions): AppDependencies {
    val paths = platformAppPaths()
    return AppDependencies(
        repository = LocalPdfRepository(
            engine = createPdfEngine(),
            rootDirectory = paths.rootDirectory,
        ),
        settings = LocalSettingsRepository(paths.rootDirectory / "settings.json"),
        actions = actions,
        platform = currentPlatform,
    )
}

@Composable
expect fun rememberAppDependencies(): AppDependencies
