@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.privatepdf.dockit.flows

import app.privatepdf.dockit.model.DocumentFile
import app.privatepdf.dockit.model.DocumentType
import app.privatepdf.dockit.model.ScannedPage
import app.privatepdf.dockit.presentation.IOSPresentationHost
import app.privatepdf.dockit.presentation.PopoverSource
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.dataWithBytes
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.getBytes
import platform.Foundation.writeToURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImageJPEGRepresentation
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.UniformTypeIdentifiers.UTTypePDF
import platform.VisionKit.VNDocumentCameraScan
import platform.VisionKit.VNDocumentCameraViewController
import platform.VisionKit.VNDocumentCameraViewControllerDelegateProtocol
import platform.darwin.NSObject

class IOSDocumentFlows(
    private val host: IOSPresentationHost,
) : DocumentFlows {
    private val pickMutex = Mutex()
    private val exportMutex = Mutex()
    private val shareMutex = Mutex()
    private val scanMutex = Mutex()

    private var activePickerDelegate: NSObject? = null
    private var activeScanDelegate: NSObject? = null

    override suspend fun pickDocuments(
        types: Set<DocumentType>,
        allowMultiple: Boolean,
    ): DocumentFlowResult<List<DocumentFile>> = pickMutex.withLock {
        if (!host.isAttached) {
            return@withLock DocumentFlowResult.Failure(
                IllegalStateException("Presentation host is not attached"),
            )
        }

        val utTypes = types.map { type ->
            when (type) {
                DocumentType.PDF -> UTTypePDF
                DocumentType.IMAGE -> UTTypeImage
            }
        }

        val result = CompletableDeferred<DocumentFlowResult<List<DocumentFile>>>()

        val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(
                controller: UIDocumentPickerViewController,
                didPickDocumentsAtURLs: List<*>,
            ) {
                activePickerDelegate = null
                CoroutineScope(Dispatchers.Default).launch {
                    val files = didPickDocumentsAtURLs.mapNotNull { item ->
                        val url = item as? NSURL ?: return@mapNotNull null
                        val name = url.lastPathComponent ?: "document"
                        val mimeType = mimeTypeForUrl(url)
                        val data = NSData.dataWithContentsOfURL(url)
                            ?: return@mapNotNull null
                        DocumentFile(name, mimeType, data.toByteArray())
                    }
                    result.complete(DocumentFlowResult.Success(files))
                }
            }

            override fun documentPickerWasCancelled(
                controller: UIDocumentPickerViewController,
            ) {
                activePickerDelegate = null
                result.complete(DocumentFlowResult.Cancelled)
            }
        }
        activePickerDelegate = delegate

        val picker = UIDocumentPickerViewController(
            forOpeningContentTypes = utTypes,
            asCopy = true,
        )
        picker.allowsMultipleSelection = allowMultiple
        picker.delegate = delegate

        val presented = host.present(picker)
        if (!presented) {
            activePickerDelegate = null
            return@withLock DocumentFlowResult.Failure(
                IllegalStateException("No view controller available for presentation"),
            )
        }

        try {
            result.await()
        } catch (e: CancellationException) {
            activePickerDelegate = null
            result.cancel()
            withContext(Dispatchers.Main) {
                picker.dismissViewControllerAnimated(false, completion = null)
            }
            throw e
        }
    }

    override suspend fun exportDocument(
        file: DocumentFile,
    ): DocumentFlowResult<Unit> = exportMutex.withLock {
        if (!host.isAttached) {
            return@withLock DocumentFlowResult.Failure(
                IllegalStateException("Presentation host is not attached"),
            )
        }

        val tempUrl = withContext(Dispatchers.Default) {
            writeTemporaryFile(file)
        } ?: return@withLock DocumentFlowResult.Failure(
            IllegalStateException("Unable to create temporary export file"),
        )

        try {
            val result = CompletableDeferred<DocumentFlowResult<Unit>>()

            val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
                override fun documentPicker(
                    controller: UIDocumentPickerViewController,
                    didPickDocumentsAtURLs: List<*>,
                ) {
                    activePickerDelegate = null
                    result.complete(DocumentFlowResult.Success(Unit))
                }

                override fun documentPickerWasCancelled(
                    controller: UIDocumentPickerViewController,
                ) {
                    activePickerDelegate = null
                    result.complete(DocumentFlowResult.Cancelled)
                }
            }
            activePickerDelegate = delegate

            val picker = UIDocumentPickerViewController(
                forExportingURLs = listOf(tempUrl),
                asCopy = true,
            )
            picker.delegate = delegate

            val presented = host.present(picker)
            if (!presented) {
                activePickerDelegate = null
                return@withLock DocumentFlowResult.Failure(
                    IllegalStateException("No view controller available for presentation"),
                )
            }

            try {
                result.await()
            } catch (e: CancellationException) {
                activePickerDelegate = null
                result.cancel()
                withContext(Dispatchers.Main) {
                    picker.dismissViewControllerAnimated(false, completion = null)
                }
                throw e
            }
        } finally {
            cleanupTemporaryFile(tempUrl)
        }
    }

    override suspend fun shareDocument(
        file: DocumentFile,
    ): DocumentFlowResult<Unit> = shareMutex.withLock {
        if (!host.isAttached) {
            return@withLock DocumentFlowResult.Failure(
                IllegalStateException("Presentation host is not attached"),
            )
        }

        val tempUrl = withContext(Dispatchers.Default) {
            writeTemporaryFile(file)
        } ?: return@withLock DocumentFlowResult.Failure(
            IllegalStateException("Unable to create temporary share file"),
        )

        try {
            val result = CompletableDeferred<DocumentFlowResult<Unit>>()

            val controller = UIActivityViewController(
                activityItems = listOf(tempUrl),
                applicationActivities = null,
            )

            controller.completionWithItemsHandler = { _, completed, _, error ->
                when {
                    error != null -> result.complete(
                        DocumentFlowResult.Failure(
                            IllegalStateException(error.localizedDescription),
                        ),
                    )
                    completed -> result.complete(DocumentFlowResult.Success(Unit))
                    else -> result.complete(DocumentFlowResult.Cancelled)
                }
            }

            val presented = host.present(
                controller,
                popoverSource = PopoverSource(
                    sourceRect = CGRectMake(0.0, 0.0, 320.0, 320.0),
                ),
            )
            if (!presented) {
                return@withLock DocumentFlowResult.Failure(
                    IllegalStateException("No view controller available for presentation"),
                )
            }

            try {
                result.await()
            } catch (e: CancellationException) {
                result.cancel()
                withContext(Dispatchers.Main) {
                    controller.dismissViewControllerAnimated(false, completion = null)
                }
                throw e
            }
        } finally {
            cleanupTemporaryFile(tempUrl)
        }
    }

    override suspend fun scanDocuments(): DocumentFlowResult<List<ScannedPage>> =
        scanMutex.withLock {
            if (!host.isAttached) {
                return@withLock DocumentFlowResult.Failure(
                    IllegalStateException("Presentation host is not attached"),
                )
            }

            val result = CompletableDeferred<DocumentFlowResult<List<ScannedPage>>>()

            val delegate = object : NSObject(),
                VNDocumentCameraViewControllerDelegateProtocol {
                override fun documentCameraViewController(
                    controller: VNDocumentCameraViewController,
                    didFinishWithScan: VNDocumentCameraScan,
                ) {
                    activeScanDelegate = null
                    CoroutineScope(Dispatchers.Default).launch {
                        val pages = (0 until didFinishWithScan.pageCount.toInt())
                            .mapNotNull { index ->
                                val image = didFinishWithScan.imageOfPageAtIndex(
                                    index.toULong(),
                                ) ?: return@mapNotNull null
                                val data = UIImageJPEGRepresentation(image, 0.92)
                                    ?: return@mapNotNull null
                                ScannedPage(data.toByteArray(), index)
                            }
                        result.complete(DocumentFlowResult.Success(pages))
                    }
                }

                override fun documentCameraViewControllerDidCancel(
                    controller: VNDocumentCameraViewController,
                ) {
                    activeScanDelegate = null
                    result.complete(DocumentFlowResult.Cancelled)
                }

                override fun documentCameraViewController(
                    controller: VNDocumentCameraViewController,
                    didFailWithError: platform.Foundation.NSError,
                ) {
                    activeScanDelegate = null
                    result.complete(
                        DocumentFlowResult.Failure(
                            IllegalStateException(didFailWithError.localizedDescription),
                        ),
                    )
                }
            }
            activeScanDelegate = delegate

            val scanner = VNDocumentCameraViewController()
            scanner.delegate = delegate

            val presented = host.present(scanner)
            if (!presented) {
                activeScanDelegate = null
                return@withLock DocumentFlowResult.Failure(
                    IllegalStateException("No view controller available for presentation"),
                )
            }

            try {
                result.await()
            } catch (e: CancellationException) {
                activeScanDelegate = null
                result.cancel()
                withContext(Dispatchers.Main) {
                    scanner.dismissViewControllerAnimated(false, completion = null)
                }
                throw e
            }
        }

    private fun mimeTypeForUrl(url: NSURL): String {
        return when (url.pathExtension?.lowercase()) {
            "pdf" -> "application/pdf"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            else -> "application/octet-stream"
        }
    }

    private fun writeTemporaryFile(file: DocumentFile): NSURL? {
        val directory = NSTemporaryDirectory() + "dockit-export"
        NSFileManager.defaultManager.createDirectoryAtPath(
            directory,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        val safeName = file.name.replace('/', '_')
        val url = NSURL.fileURLWithPath("$directory/${NSUUID().UUIDString}-$safeName")
        val written = file.bytes.toNSData().writeToURL(url, atomically = true)
        return if (written) url else null
    }

    private fun cleanupTemporaryFile(url: NSURL) {
        NSFileManager.defaultManager.removeItemAtURL(url, error = null)
    }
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
        output.usePinned { pinned ->
            getBytes(pinned.addressOf(0), output.size.toULong())
        }
    }
    return output
}
