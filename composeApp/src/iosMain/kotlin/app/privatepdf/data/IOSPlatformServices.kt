@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.privatepdf.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.ImageInput
import app.privatepdf.dockit.flows.IOSDocumentFlows
import app.privatepdf.dockit.presentation.IOSPresentationHost
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIApplication

class IOSPlatformActions(
    host: IOSPresentationHost,
) : PlatformActions {
    private val documentFlows = IOSDocumentFlows(host)

    override suspend fun pickDocuments(): List<ImportedFile> =
        documentFlows.pickDocuments(
            types = documentTypeForPdf(),
            allowMultiple = true,
        ).toListOrEmpty { it.toImportedFile() }

    override suspend fun pickImages(): List<ImportedFile> =
        documentFlows.pickDocuments(
            types = documentTypeForImage(),
            allowMultiple = true,
        ).toListOrEmpty { it.toImportedFile() }

    override suspend fun scanDocuments(): List<ImageInput> =
        documentFlows.scanDocuments().toImageInputList()

    override suspend fun exportFile(file: ConvertedFile): ExportResult =
        documentFlows.exportDocument(file.toDocumentFile())
            .toExportResult(ExportResult.SAVED)

    override suspend fun shareFile(file: ConvertedFile): ExportResult =
        documentFlows.shareDocument(file.toDocumentFile())
            .toExportResult(ExportResult.SHARED)

    override suspend fun purchasePro(): PurchaseResult =
        IOSBillingManager().purchasePro()

    override suspend fun restorePurchases(): Boolean =
        IOSBillingManager().restorePurchases()

    override suspend fun openUrl(url: String) {
        require(url.startsWith("https://") || url.startsWith("mailto:")) {
            "Unsupported link"
        }
        val target = NSURL(string = url)
            ?: throw IllegalArgumentException("Invalid link")
        withContext(Dispatchers.Main) {
            UIApplication.sharedApplication.openURL(target)
        }
    }
}

actual val currentPlatform: AppPlatform = AppPlatform.IOS

actual fun platformAppPaths(): AppPaths {
    val applicationSupport = NSSearchPathForDirectoriesInDomains(
        NSApplicationSupportDirectory,
        NSUserDomainMask,
        true,
    ).firstOrNull() ?: NSTemporaryDirectory()
    val root = "$applicationSupport/PwarPdf".toPath()
    return AppPaths(root, (NSTemporaryDirectory() + "PwarPdf").toPath())
}

@Composable
actual fun rememberPlatformActions(): PlatformActions {
    val host = LocalIOSPresentationHost.current
    return remember(host) { IOSPlatformActions(host) }
}

@Composable
actual fun rememberAppDependencies(): AppDependencies {
    val actions = rememberPlatformActions()
    return remember(actions) { createAppDependencies(actions) }
}
