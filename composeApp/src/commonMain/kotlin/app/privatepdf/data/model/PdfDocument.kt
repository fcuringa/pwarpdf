package app.privatepdf.data.model

import kotlinx.datetime.Instant

data class PdfDocument(
    val id: String,
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val createdAt: Instant,
    val modifiedAt: Instant,
    val thumbnailPath: String? = null,
    val isFavorite: Boolean = false,
    val folderId: String? = null,
)

data class PdfFolder(
    val id: String,
    val name: String,
    val createdAt: Instant,
)
