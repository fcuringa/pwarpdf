@file:OptIn(kotlin.time.ExperimentalTime::class)

package app.privatepdf.data

import app.privatepdf.data.model.CompressQuality
import app.privatepdf.data.model.ConversionFormat
import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.FormField
import app.privatepdf.data.model.ImageInput
import app.privatepdf.data.model.LibraryMetadata
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.data.model.PdfFolder
import app.privatepdf.data.model.ProtectionOptions
import app.privatepdf.data.model.RedactionBox
import app.privatepdf.data.model.SearchResult
import app.privatepdf.data.model.SignatureMark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer

class LocalPdfRepository(
    private val engine: PdfEngine,
    private val rootDirectory: Path,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
    private val clock: Clock = Clock.System,
) : PdfRepository {
    private val documentsDirectory = rootDirectory / "documents"
    private val metadataPath = rootDirectory / "library.json"
    private val metadata = MutableStateFlow(LibraryMetadata())
    private val mutex = Mutex()
    private var loaded = false
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    override fun observeDocuments(): Flow<List<PdfDocument>> = flow {
        ensureLoaded()
        emitAll(metadata.map { value ->
            value.documents.sortedByDescending { it.modifiedAt }
        })
    }

    override fun observeFolders(): Flow<List<PdfFolder>> = flow {
        ensureLoaded()
        emitAll(metadata.map { value ->
            value.folders.sortedBy { it.name.lowercase() }
        })
    }

    override suspend fun getDocument(id: String): PdfDocument? {
        ensureLoaded()
        return mutex.withLock { metadata.value.documents.firstOrNull { it.id == id } }
    }

    override suspend fun importDocument(sourcePath: String, displayName: String): PdfDocument =
        withContext(Dispatchers.Default) {
            val bytes = fileSystem.source(sourcePath.toPath()).buffer().use { it.readByteArray() }
            importDocumentBytes(bytes, displayName)
        }

    override suspend fun importDocumentBytes(bytes: ByteArray, displayName: String): PdfDocument =
        withContext(Dispatchers.Default) {
            require(bytes.isNotEmpty()) { "The selected file is empty" }
            val info = engine.inspect(bytes)
            writeNewDocument(bytes, displayName, info.pageCount, info.isProtected)
        }

    override suspend fun createFromImages(
        images: List<ImageInput>,
        displayName: String,
    ): PdfDocument = withContext(Dispatchers.Default) {
        require(images.isNotEmpty()) { "Add at least one image" }
        val bytes = engine.imagesToPdf(images)
        val info = engine.inspect(bytes)
        writeNewDocument(bytes, displayName, info.pageCount, info.isProtected)
    }

    override suspend fun deleteDocument(id: String) {
        ensureLoaded()
        val document = mutex.withLock { metadata.value.documents.firstOrNull { it.id == id } }
            ?: throw IllegalArgumentException("Document not found")
        updateMetadata { current ->
            current.copy(documents = current.documents.filterNot { it.id == id }) to Unit
        }
        deleteIfExists(document.path.toPath())
        document.thumbnailPath?.let { deleteIfExists(it.toPath()) }
    }

    override suspend fun renameDocument(id: String, newName: String) {
        val cleaned = cleanDisplayName(newName)
        updateDocument(id) { it.copy(name = cleaned, modifiedAt = clock.now()) }
    }

    override suspend fun setFavorite(id: String, favorite: Boolean) {
        updateDocument(id) { it.copy(isFavorite = favorite, modifiedAt = clock.now()) }
    }

    override suspend fun createFolder(name: String): PdfFolder {
        val cleaned = name.trim()
        require(cleaned.isNotEmpty()) { "Folder name cannot be blank" }
        ensureLoaded()
        return updateMetadata { current ->
            require(current.folders.none { it.name.equals(cleaned, ignoreCase = true) }) {
                "A folder with this name already exists"
            }
            val folder = PdfFolder(createDocumentId(), cleaned, clock.now())
            current.copy(folders = current.folders + folder) to folder
        }
    }

    override suspend fun deleteFolder(id: String) {
        updateMetadata { current ->
            current.copy(
                folders = current.folders.filterNot { it.id == id },
                documents = current.documents.map {
                    if (it.folderId == id) it.copy(folderId = null) else it
                },
            ) to Unit
        }
    }

    override suspend fun moveToFolder(documentId: String, folderId: String?) {
        ensureLoaded()
        if (folderId != null) {
            check(mutex.withLock { metadata.value.folders.any { it.id == folderId } }) {
                "Folder not found"
            }
        }
        updateDocument(documentId) { it.copy(folderId = folderId, modifiedAt = clock.now()) }
    }

    override suspend fun mergeDocuments(
        documentIds: List<String>,
        outputName: String,
    ): PdfDocument = withContext(Dispatchers.Default) {
        require(documentIds.size >= 2) { "Select at least two documents" }
        val documents = documentIds.map { requireDocument(it) }
        val inputs = documents.map { readBytes(it.path) }
        val merged = engine.merge(inputs)
        val info = engine.inspect(merged)
        writeNewDocument(merged, outputName, info.pageCount, info.isProtected)
    }

    override suspend fun splitDocument(
        documentId: String,
        pageRanges: List<IntRange>,
        outputNames: List<String>,
    ): List<PdfDocument> = withContext(Dispatchers.Default) {
        require(pageRanges.isNotEmpty()) { "Add at least one page range" }
        require(pageRanges.size == outputNames.size) { "Each range needs an output name" }
        val document = requireDocument(documentId)
        validateRanges(pageRanges, document.pageCount)
        val outputs = engine.split(readBytes(document.path), pageRanges)
        outputs.mapIndexed { index, bytes ->
            val info = engine.inspect(bytes)
            writeNewDocument(bytes, outputNames[index], info.pageCount, info.isProtected)
        }
    }

    override suspend fun compressDocument(
        documentId: String,
        quality: CompressQuality,
    ): PdfDocument = withContext(Dispatchers.Default) {
        val document = requireDocument(documentId)
        val compressed = engine.compress(readBytes(document.path), quality)
        val info = engine.inspect(compressed)
        writeNewDocument(
            bytes = compressed,
            displayName = "${document.name.removeSuffix(".pdf")}-compressed.pdf",
            pageCount = info.pageCount,
            isProtected = info.isProtected,
        )
    }

    override suspend fun organizeDocument(
        documentId: String,
        pageOrder: List<Int>,
        rotations: Map<Int, Int>,
        outputName: String,
    ): PdfDocument = withContext(Dispatchers.Default) {
        val document = requireDocument(documentId)
        validatePageOrder(pageOrder, document.pageCount)
        val bytes = engine.organize(readBytes(document.path), pageOrder, rotations)
        val info = engine.inspect(bytes)
        writeNewDocument(bytes, outputName, info.pageCount, info.isProtected)
    }

    override suspend fun protectDocument(
        documentId: String,
        options: ProtectionOptions,
    ): PdfDocument = withContext(Dispatchers.Default) {
        require(options.userPassword.isNotEmpty()) { "A user password is required" }
        require(options.ownerPassword.isNotEmpty()) { "An owner password is required" }
        val document = requireDocument(documentId)
        val bytes = engine.protect(readBytes(document.path), options)
        val info = engine.inspect(bytes, options.userPassword)
        writeNewDocument(
            bytes,
            "${document.name.removeSuffix(".pdf")}-protected.pdf",
            info.pageCount,
            true,
        )
    }

    override suspend fun redactDocument(
        documentId: String,
        redactions: List<RedactionBox>,
        password: String?,
    ): PdfDocument = withContext(Dispatchers.Default) {
        require(redactions.isNotEmpty()) { "Add at least one redaction" }
        val document = requireDocument(documentId)
        require(redactions.all { it.pageIndex < document.pageCount }) { "Invalid redaction page" }
        val bytes = engine.redact(readBytes(document.path), redactions, password)
        val info = engine.inspect(bytes)
        writeNewDocument(
            bytes,
            "${document.name.removeSuffix(".pdf")}-redacted.pdf",
            info.pageCount,
            info.isProtected,
        )
    }

    override suspend fun signDocument(
        documentId: String,
        signatures: List<SignatureMark>,
        formValues: Map<String, String>,
        password: String?,
    ): PdfDocument = withContext(Dispatchers.Default) {
        require(signatures.isNotEmpty() || formValues.isNotEmpty()) {
            "Add a signature or fill at least one field"
        }
        val document = requireDocument(documentId)
        require(signatures.all { it.pageIndex < document.pageCount }) { "Invalid signature page" }
        val bytes = engine.sign(readBytes(document.path), signatures, formValues, password)
        val info = engine.inspect(bytes)
        writeNewDocument(
            bytes,
            "${document.name.removeSuffix(".pdf")}-signed.pdf",
            info.pageCount,
            info.isProtected,
        )
    }

    override suspend fun convertDocument(
        documentId: String,
        format: ConversionFormat,
        password: String?,
    ): List<ConvertedFile> = withContext(Dispatchers.Default) {
        val document = requireDocument(documentId)
        engine.convert(readBytes(document.path), format, password)
    }

    override suspend fun search(query: String): List<SearchResult> = withContext(Dispatchers.Default) {
        val cleaned = query.trim()
        if (cleaned.length < 2) return@withContext emptyList()
        ensureLoaded()
        val documents = mutex.withLock { metadata.value.documents }
        documents.flatMap { document ->
            val pages = runCatching { engine.extractText(readBytes(document.path)) }.getOrNull()
                ?: return@flatMap emptyList()
            pages.mapNotNull { page ->
                val normalized = page.text.replace(Regex("\\s+"), " ").trim()
                val index = normalized.indexOf(cleaned, ignoreCase = true)
                if (index < 0) null
                else SearchResult(document, page.pageIndex, createSnippet(normalized, index, cleaned.length))
            }
        }
    }

    override suspend fun formFields(documentId: String, password: String?): List<FormField> =
        withContext(Dispatchers.Default) {
            val document = requireDocument(documentId)
            engine.formFields(readBytes(document.path), password)
        }

    override suspend fun renderPage(
        documentId: String,
        pageIndex: Int,
        password: String?,
    ): ByteArray = withContext(Dispatchers.Default) {
        val document = requireDocument(documentId)
        require(pageIndex in 0 until document.pageCount) { "Invalid page index" }
        engine.renderPage(readBytes(document.path), pageIndex, password)
    }

    override suspend fun readDocument(documentId: String): ByteArray = withContext(Dispatchers.Default) {
        val document = requireDocument(documentId)
        readBytes(document.path)
    }

    override suspend fun exportDocument(documentId: String, destinationPath: String) {
        val document = requireDocument(documentId)
        val bytes = readBytes(document.path)
        val destination = destinationPath.toPath()
        destination.parent?.let { fileSystem.createDirectories(it) }
        fileSystem.sink(destination).buffer().use { it.write(bytes) }
    }

    private suspend fun ensureLoaded() {
        mutex.withLock {
            if (loaded) return
            fileSystem.createDirectories(documentsDirectory)
            val restored = if (fileSystem.exists(metadataPath)) {
                val encoded = fileSystem.source(metadataPath).buffer().use { it.readUtf8() }
                json.decodeFromString(LibraryMetadata.serializer(), encoded)
            } else {
                LibraryMetadata()
            }
            metadata.value = restored
            loaded = true
        }
    }

    private suspend fun requireDocument(id: String): PdfDocument {
        ensureLoaded()
        return mutex.withLock { metadata.value.documents.firstOrNull { it.id == id } }
            ?: throw IllegalArgumentException("Document not found")
    }

    private suspend fun updateDocument(id: String, transform: (PdfDocument) -> PdfDocument) {
        updateMetadata { current ->
            val index = current.documents.indexOfFirst { it.id == id }
            require(index >= 0) { "Document not found" }
            val documents = current.documents.toMutableList()
            documents[index] = transform(documents[index])
            current.copy(documents = documents) to Unit
        }
    }

    private suspend fun <T> updateMetadata(update: (LibraryMetadata) -> Pair<LibraryMetadata, T>): T {
        ensureLoaded()
        return mutex.withLock {
            val (updated, result) = update(metadata.value)
            persistMetadata(updated)
            metadata.value = updated
            result
        }
    }

    private fun persistMetadata(value: LibraryMetadata) {
        fileSystem.createDirectories(rootDirectory)
        val temporary = rootDirectory / "library.json.tmp"
        fileSystem.sink(temporary).buffer().use {
            it.writeUtf8(json.encodeToString(LibraryMetadata.serializer(), value))
        }
        fileSystem.atomicMove(temporary, metadataPath)
    }

    private suspend fun writeNewDocument(
        bytes: ByteArray,
        displayName: String,
        pageCount: Int,
        isProtected: Boolean,
    ): PdfDocument {
        val id = createDocumentId()
        val now = clock.now()
        val cleanedName = cleanDisplayName(displayName)
        val path = documentsDirectory / "$id-${safeFileName(cleanedName)}"
        fileSystem.createDirectories(documentsDirectory)
        val temporary = documentsDirectory / "$id.upload"
        fileSystem.sink(temporary).buffer().use { it.write(bytes) }
        fileSystem.atomicMove(temporary, path)
        val document = PdfDocument(
            id = id,
            name = cleanedName,
            path = path.toString(),
            sizeBytes = bytes.size.toLong(),
            pageCount = pageCount,
            createdAt = now,
            modifiedAt = now,
            isProtected = isProtected,
        )
        return try {
            updateMetadata { current ->
                current.copy(documents = current.documents + document) to document
            }
        } catch (error: Throwable) {
            deleteIfExists(path)
            throw error
        }
    }

    private fun readBytes(path: String): ByteArray =
        fileSystem.source(path.toPath()).buffer().use { it.readByteArray() }

    private fun deleteIfExists(path: Path) {
        if (fileSystem.exists(path)) fileSystem.delete(path)
    }

    private fun validateRanges(ranges: List<IntRange>, pageCount: Int) {
        require(ranges.all { it.first >= 0 && it.last >= it.first && it.last < pageCount }) {
            "Page ranges must be within 1-${pageCount}"
        }
    }

    private fun validatePageOrder(order: List<Int>, pageCount: Int) {
        require(order.isNotEmpty()) { "Keep at least one page" }
        require(order.distinct().size == order.size && order.all { it in 0 until pageCount }) {
            "Page order contains a duplicate or invalid page"
        }
    }

    private fun cleanDisplayName(name: String): String {
        val withoutExtension = name.trim().substringAfterLast('/').substringAfterLast('\\')
        val cleaned = withoutExtension.ifBlank { "Untitled" }
        return if (cleaned.endsWith(".pdf", ignoreCase = true)) cleaned else "$cleaned.pdf"
    }

    private fun safeFileName(name: String): String {
        val cleaned = name.map { character ->
            if (character.isLetterOrDigit() || character in "._-") character else '_'
        }.joinToString("")
        return cleaned.ifBlank { "document.pdf" }.takeLast(180)
    }

    private fun createSnippet(text: String, matchIndex: Int, matchLength: Int): String {
        val start = (matchIndex - 48).coerceAtLeast(0)
        val end = (matchIndex + matchLength + 96).coerceAtMost(text.length)
        return buildString {
            if (start > 0) append('…')
            append(text.substring(start, end).trim())
            if (end < text.length) append('…')
        }
    }
}
