package app.privatepdf.data

import app.privatepdf.data.model.PdfDocument
import app.privatepdf.data.model.PdfFolder
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for PDF document operations.
 * Platform-specific implementations handle file I/O.
 *
 * IMPORTANT: All operations are local-only. No network calls.
 */
interface PdfRepository {
    fun observeDocuments(): Flow<List<PdfDocument>>
    fun observeFolders(): Flow<List<PdfFolder>>
    suspend fun getDocument(id: String): PdfDocument?
    suspend fun importDocument(sourcePath: String, displayName: String): PdfDocument
    suspend fun deleteDocument(id: String)
    suspend fun renameDocument(id: String, newName: String)
    suspend fun createFolder(name: String): PdfFolder
    suspend fun moveToFolder(documentId: String, folderId: String?)
    suspend fun mergeDocuments(documentIds: List<String>, outputName: String): PdfDocument
    suspend fun splitDocument(documentId: String, pageRanges: List<IntRange>, outputNames: List<String>): List<PdfDocument>
    suspend fun compressDocument(documentId: String, quality: CompressQuality): PdfDocument
    suspend fun rotatePage(documentId: String, pageIndex: Int, degrees: Int)
    suspend fun deletePages(documentId: String, pageIndices: List<Int>)
    suspend fun reorderPages(documentId: String, newOrder: List<Int>)
}

enum class CompressQuality {
    LOW, MEDIUM, HIGH
}
