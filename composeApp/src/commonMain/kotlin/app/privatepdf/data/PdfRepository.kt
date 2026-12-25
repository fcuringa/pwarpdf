package app.privatepdf.data

import app.privatepdf.data.model.CompressQuality
import app.privatepdf.data.model.ConversionFormat
import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.FormField
import app.privatepdf.data.model.ImageInput
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.data.model.PdfFolder
import app.privatepdf.data.model.ProtectionOptions
import app.privatepdf.data.model.RedactionBox
import app.privatepdf.data.model.SearchResult
import app.privatepdf.data.model.SignatureMark
import kotlinx.coroutines.flow.Flow

interface PdfRepository {
    fun observeDocuments(): Flow<List<PdfDocument>>
    fun observeFolders(): Flow<List<PdfFolder>>
    suspend fun getDocument(id: String): PdfDocument?
    suspend fun importDocument(sourcePath: String, displayName: String): PdfDocument
    suspend fun importDocumentBytes(bytes: ByteArray, displayName: String): PdfDocument
    suspend fun createFromImages(images: List<ImageInput>, displayName: String): PdfDocument
    suspend fun deleteDocument(id: String)
    suspend fun renameDocument(id: String, newName: String)
    suspend fun setFavorite(id: String, favorite: Boolean)
    suspend fun createFolder(name: String): PdfFolder
    suspend fun deleteFolder(id: String)
    suspend fun moveToFolder(documentId: String, folderId: String?)
    suspend fun mergeDocuments(documentIds: List<String>, outputName: String): PdfDocument
    suspend fun splitDocument(
        documentId: String,
        pageRanges: List<IntRange>,
        outputNames: List<String>,
    ): List<PdfDocument>
    suspend fun compressDocument(documentId: String, quality: CompressQuality): PdfDocument
    suspend fun organizeDocument(
        documentId: String,
        pageOrder: List<Int>,
        rotations: Map<Int, Int>,
        outputName: String,
    ): PdfDocument
    suspend fun protectDocument(documentId: String, options: ProtectionOptions): PdfDocument
    suspend fun redactDocument(
        documentId: String,
        redactions: List<RedactionBox>,
        password: String? = null,
    ): PdfDocument
    suspend fun signDocument(
        documentId: String,
        signatures: List<SignatureMark>,
        formValues: Map<String, String>,
        password: String? = null,
    ): PdfDocument
    suspend fun convertDocument(
        documentId: String,
        format: ConversionFormat,
        password: String? = null,
    ): List<ConvertedFile>
    suspend fun search(query: String): List<SearchResult>
    suspend fun formFields(documentId: String, password: String? = null): List<FormField>
    suspend fun renderPage(documentId: String, pageIndex: Int, password: String? = null): ByteArray
    suspend fun readDocument(documentId: String): ByteArray
    suspend fun exportDocument(documentId: String, destinationPath: String)
}
