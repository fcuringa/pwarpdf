@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.privatepdf.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.ImageInput
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSUUID
import platform.Foundation.dataWithBytes
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.getBytes
import platform.Foundation.writeToURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.UniformTypeIdentifiers.UTTypePDF
import platform.VisionKit.VNDocumentCameraScan
import platform.VisionKit.VNDocumentCameraViewController
import platform.VisionKit.VNDocumentCameraViewControllerDelegateProtocol
import platform.darwin.NSObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object IOSPresentation {
    var rootViewController: UIViewController? = null
}

class IOSPlatformActions : PlatformActions {
    private val pickerMutex = Mutex()
    private val exportMutex = Mutex()
    private val scanMutex = Mutex()
    private var pickerDelegate: Any? = null
    private var scannerDelegate: Any? = null

    override suspend fun pickDocuments(): List<ImportedFile> = pickerMutex.withLock {
        pickFiles(listOf(UTTypePDF), "document.pdf")
    }

    override suspend fun pickImages(): List<ImportedFile> = pickerMutex.withLock {
        pickFiles(listOf(UTTypeImage), "image.jpg")
    }

    override suspend fun scanDocuments(): List<ImageInput> = scanMutex.withLock {
        suspendCancellableCoroutine { continuation ->
            val delegate = object : NSObject(), VNDocumentCameraViewControllerDelegateProtocol {
                override fun documentCameraViewController(
                    controller: VNDocumentCameraViewController,
                    didFinishWithScan: VNDocumentCameraScan,
                ) {
                    val images = (0 until didFinishWithScan.pageCount.toInt()).mapNotNull { index ->
                        val image = didFinishWithScan.imageOfPageAtIndex(index.toULong())
                        val data = UIImageJPEGRepresentation(image, 0.92) ?: return@mapNotNull null
                        ImageInput("scan-${index + 1}.jpg", data.toByteArray())
                    }
                    scannerDelegate = null
                    if (continuation.isActive) continuation.resume(images)
                }

                override fun documentCameraViewControllerDidCancel(controller: VNDocumentCameraViewController) {
                    scannerDelegate = null
                    if (continuation.isActive) continuation.resume(emptyList())
                }

                override fun documentCameraViewController(
                    controller: VNDocumentCameraViewController,
                    didFailWithError: platform.Foundation.NSError,
                ) {
                    scannerDelegate = null
                    if (continuation.isActive) {
                        continuation.resumeWithException(
                            IllegalStateException(didFailWithError.localizedDescription),
                        )
                    }
                }
            }
            scannerDelegate = delegate
            val scanner = VNDocumentCameraViewController()
            scanner.delegate = delegate
            continuation.invokeOnCancellation { scannerDelegate = null }
            presenter().presentViewController(scanner, animated = true, completion = null)
        }
    }

    override suspend fun exportFile(file: ConvertedFile): ExportResult = exportMutex.withLock {
        val url = writeTemporaryFile(file)
        suspendCancellableCoroutine { continuation ->
            val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
                override fun documentPicker(
                    controller: UIDocumentPickerViewController,
                    didPickDocumentsAtURLs: List<*>,
                ) {
                    pickerDelegate = null
                    if (continuation.isActive) continuation.resume(ExportResult.SAVED)
                }

                override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                    pickerDelegate = null
                    if (continuation.isActive) continuation.resume(ExportResult.CANCELLED)
                }
            }
            pickerDelegate = delegate
            val picker = UIDocumentPickerViewController(
                forExportingURLs = listOf(url),
                asCopy = true,
            )
            picker.delegate = delegate
            continuation.invokeOnCancellation { pickerDelegate = null }
            presenter().presentViewController(picker, animated = true, completion = null)
        }
    }

    override suspend fun shareFile(file: ConvertedFile): ExportResult {
        val url = writeTemporaryFile(file)
        val controller = UIActivityViewController(
            activityItems = listOf(url),
            applicationActivities = null,
        )
        controller.popoverPresentationController?.sourceView = presenter().view
        controller.popoverPresentationController?.sourceRect = CGRectMake(0.0, 0.0, 320.0, 320.0)
        withContext(Dispatchers.Main) {
            presenter().presentViewController(controller, animated = true, completion = null)
        }
        return ExportResult.SHARED
    }

    override suspend fun purchasePro(): PurchaseResult = IOSBillingManager(presenter()).purchasePro()

    override suspend fun restorePurchases(): Boolean = IOSBillingManager(presenter()).restorePurchases()

    override suspend fun openUrl(url: String) {
        require(url.startsWith("https://") || url.startsWith("mailto:")) { "Unsupported link" }
        val target = NSURL(string = url) ?: throw IllegalArgumentException("Invalid link")
        withContext(Dispatchers.Main) {
            UIApplication.sharedApplication.openURL(target)
        }
    }

    private suspend fun pickFiles(
        types: List<UTType>,
        fallbackName: String,
    ): List<ImportedFile> = suspendCancellableCoroutine { continuation ->
        val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(
                controller: UIDocumentPickerViewController,
                didPickDocumentsAtURLs: List<*>,
            ) {
                val files = didPickDocumentsAtURLs.mapNotNull { item ->
                    val url = item as? NSURL ?: return@mapNotNull null
                    val data = NSData.dataWithContentsOfURL(url) ?: return@mapNotNull null
                    ImportedFile(url.lastPathComponent ?: fallbackName, data.toByteArray())
                }
                pickerDelegate = null
                if (continuation.isActive) continuation.resume(files)
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                pickerDelegate = null
                if (continuation.isActive) continuation.resume(emptyList())
            }
        }
        pickerDelegate = delegate
        val picker = UIDocumentPickerViewController(
            forOpeningContentTypes = types,
            asCopy = true,
        )
        picker.allowsMultipleSelection = true
        picker.delegate = delegate
        continuation.invokeOnCancellation { pickerDelegate = null }
        presenter().presentViewController(picker, animated = true, completion = null)
    }

    private fun writeTemporaryFile(file: ConvertedFile): NSURL {
        val directory = NSTemporaryDirectory() + "pwarpdf-export"
        NSFileManager.defaultManager.createDirectoryAtPath(
            directory,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        val safeName = file.name.replace('/', '_')
        val url = NSURL.fileURLWithPath("$directory/${NSUUID().UUIDString}-$safeName")
        check(file.bytes.toNSData().writeToURL(url, atomically = true)) { "Unable to create share file" }
        return url
    }

    private fun presenter(): UIViewController = IOSPresentation.rootViewController
        ?: throw IllegalStateException("No view controller is available for presentation")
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
actual fun rememberPlatformActions(): PlatformActions = remember { IOSPlatformActions() }

@Composable
actual fun rememberAppDependencies(): AppDependencies {
    val actions = rememberPlatformActions()
    return remember(actions) { createAppDependencies(actions) }
}

private fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { pinned ->
        NSData.dataWithBytes(pinned.addressOf(0), size.toULong())
    }
}

private fun NSData.toByteArray(): ByteArray {
    val output = ByteArray(length.toInt())
    if (output.isNotEmpty()) {
        val data = this
        output.usePinned { pinned ->
            data.getBytes(pinned.addressOf(0), output.size.toULong())
        }
    }
    return output
}
