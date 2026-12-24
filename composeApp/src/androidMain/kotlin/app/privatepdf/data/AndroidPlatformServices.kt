package app.privatepdf.data

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.core.content.FileProvider
import app.privatepdf.PrivatePdfApplication
import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.ImageInput
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.Path
import okio.Path.Companion.toPath

class AndroidPlatformActions(
    private val activity: Activity,
) : PlatformActions {
    lateinit var documentLauncher: ActivityResultLauncher<Array<String>>
    lateinit var imageLauncher: ActivityResultLauncher<Array<String>>
    lateinit var exportLauncher: ActivityResultLauncher<String>
    lateinit var scannerLauncher: ActivityResultLauncher<IntentSenderRequest>

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pickerMutex = Mutex()
    private val exportMutex = Mutex()
    private val scanMutex = Mutex()
    private var documentResult: CompletableDeferred<List<ImportedFile>>? = null
    private var imageResult: CompletableDeferred<List<ImportedFile>>? = null
    private var scanResult: CompletableDeferred<List<ImageInput>>? = null
    private var exportResult: CompletableDeferred<ExportResult>? = null
    private var pendingExportFile: ConvertedFile? = null

    override suspend fun pickDocuments(): List<ImportedFile> = pickerMutex.withLock {
        val deferred = CompletableDeferred<List<ImportedFile>>()
        documentResult = deferred
        try {
            withContext(Dispatchers.Main) {
                documentLauncher.launch(arrayOf("application/pdf"))
            }
            deferred.await()
        } finally {
            documentResult = null
        }
    }

    override suspend fun pickImages(): List<ImportedFile> = pickerMutex.withLock {
        val deferred = CompletableDeferred<List<ImportedFile>>()
        imageResult = deferred
        try {
            withContext(Dispatchers.Main) {
                imageLauncher.launch(arrayOf("image/png", "image/jpeg"))
            }
            deferred.await()
        } finally {
            imageResult = null
        }
    }

    override suspend fun scanDocuments(): List<ImageInput> = scanMutex.withLock {
        val deferred = CompletableDeferred<List<ImageInput>>()
        scanResult = deferred
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(30)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        val scanner = GmsDocumentScanning.getClient(options)
        try {
            withContext(Dispatchers.Main) {
                scanner.getStartScanIntent(activity)
                    .addOnSuccessListener { intentSender ->
                        scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                    }
                    .addOnFailureListener { error -> deferred.completeExceptionally(error) }
            }
            deferred.await()
        } finally {
            scanResult = null
        }
    }

    override suspend fun exportFile(file: ConvertedFile): ExportResult = exportMutex.withLock {
        val deferred = CompletableDeferred<ExportResult>()
        exportResult = deferred
        pendingExportFile = file
        try {
            withContext(Dispatchers.Main) { exportLauncher.launch(file.name) }
            deferred.await()
        } finally {
            exportResult = null
            pendingExportFile = null
        }
    }

    override suspend fun shareFile(file: ConvertedFile): ExportResult {
        val sharedDirectory = File(activity.cacheDir, "shared").apply { mkdirs() }
        val output = File(sharedDirectory, file.name.replace('/', '_'))
        output.writeBytes(file.bytes)
        val uri = FileProvider.getUriForFile(
            activity,
            "${activity.packageName}.fileprovider",
            output,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = file.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("Document", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        withContext(Dispatchers.Main) {
            activity.startActivity(Intent.createChooser(intent, "Share document"))
        }
        return ExportResult.SHARED
    }

    override suspend fun purchasePro(): PurchaseResult = AndroidBillingManager(activity).purchasePro()

    override suspend fun restorePurchases(): Boolean = AndroidBillingManager(activity).restorePurchases()

    override suspend fun openUrl(url: String) {
        require(url.startsWith("https://") || url.startsWith("mailto:")) { "Unsupported link" }
        withContext(Dispatchers.Main) {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    fun onDocumentsPicked(uris: List<Uri>) {
        ioScope.launch {
            val files = uris.map { readImportedFile(it, "document.pdf") }
            documentResult?.complete(files)
        }
    }

    fun onImagesPicked(uris: List<Uri>) {
        ioScope.launch {
            val files = uris.map { readImportedFile(it, "image.jpg") }
            imageResult?.complete(files)
        }
    }

    fun onExportPicked(uri: Uri?) {
        ioScope.launch {
            val file = pendingExportFile
            val result = if (uri == null || file == null) {
                ExportResult.CANCELLED
            } else {
                try {
                    activity.contentResolver.openOutputStream(uri, "wt")?.use { it.write(file.bytes) }
                        ?: throw IllegalStateException("Unable to open export destination")
                    ExportResult.SAVED
                } catch (error: Throwable) {
                    exportResult?.completeExceptionally(error)
                    return@launch
                }
            }
            exportResult?.complete(result)
        }
    }

    fun onScanResult(result: ActivityResult) {
        ioScope.launch {
            val scan = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val images = scan?.pages.orEmpty().mapIndexed { index, page ->
                ImageInput("scan-${index + 1}.jpg", readBytes(page.imageUri))
            }
            scanResult?.complete(images)
        }
    }

    private fun readImportedFile(uri: Uri, fallbackName: String): ImportedFile {
        val name = activity.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment ?: fallbackName
        return ImportedFile(name, readBytes(uri))
    }

    private fun readBytes(uri: Uri): ByteArray =
        activity.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Unable to read selected file")
}

actual val currentPlatform: AppPlatform = AppPlatform.ANDROID

actual fun platformAppPaths(): AppPaths {
    val context = PrivatePdfApplication.instance
    val root = File(context.filesDir, "pwarpdf")
    val cache = File(context.cacheDir, "pwarpdf")
    return AppPaths(root.absolutePath.toPath(), cache.absolutePath.toPath())
}

@Composable
actual fun rememberPlatformActions(): PlatformActions {
    val activity = requireNotNull(LocalActivity.current) { "PwarPdf requires an Activity host" }
    val actions = remember(activity) { AndroidPlatformActions(activity) }
    actions.documentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
        actions::onDocumentsPicked,
    )
    actions.imageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
        actions::onImagesPicked,
    )
    actions.exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*"),
        actions::onExportPicked,
    )
    actions.scannerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
        actions::onScanResult,
    )
    return actions
}

@Composable
actual fun rememberAppDependencies(): AppDependencies {
    val actions = rememberPlatformActions()
    val dependencies = remember(actions) { createAndroidAppDependencies(actions) }
    return dependencies
}

private fun createAndroidAppDependencies(actions: PlatformActions): AppDependencies =
    createAppDependencies(actions)
