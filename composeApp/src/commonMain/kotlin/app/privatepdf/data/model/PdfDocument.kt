@file:OptIn(kotlin.time.ExperimentalTime::class)

package app.privatepdf.data.model

import kotlin.time.Instant
import kotlinx.serialization.Serializable

@Serializable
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
    val isProtected: Boolean = false,
    val folderId: String? = null,
)

@Serializable
data class PdfFolder(
    val id: String,
    val name: String,
    val createdAt: Instant,
)

@Serializable
data class LibraryMetadata(
    val documents: List<PdfDocument> = emptyList(),
    val folders: List<PdfFolder> = emptyList(),
)

data class PdfInfo(
    val pageCount: Int,
    val title: String? = null,
    val isProtected: Boolean = false,
)

data class PageText(
    val pageIndex: Int,
    val text: String,
)

data class FormField(
    val name: String,
    val type: String,
    val value: String,
)

data class SearchResult(
    val document: PdfDocument,
    val pageIndex: Int,
    val snippet: String,
)

data class ConvertedFile(
    val name: String,
    val bytes: ByteArray,
    val mimeType: String,
)

data class ImageInput(
    val name: String,
    val bytes: ByteArray,
    val filter: ScanFilter = ScanFilter.AUTO,
)

enum class ScanFilter {
    AUTO,
    BLACK_AND_WHITE,
    COLOR,
    GRAYSCALE,
}

data class ProtectionOptions(
    val userPassword: String,
    val ownerPassword: String,
    val allowPrinting: Boolean = true,
    val allowCopying: Boolean = false,
    val allowEditing: Boolean = false,
)

data class RedactionBox(
    val pageIndex: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {
    init {
        require(pageIndex >= 0) { "Page index must be non-negative" }
        require(x in 0f..1f && y in 0f..1f) { "Redaction origin must be normalized" }
        require(width > 0f && height > 0f && x + width <= 1f && y + height <= 1f) {
            "Redaction bounds must fit inside the page"
        }
    }
}

data class SignaturePoint(
    val x: Float,
    val y: Float,
)

data class SignatureMark(
    val pageIndex: Int,
    val strokes: List<List<SignaturePoint>>,
) {
    init {
        require(pageIndex >= 0) { "Page index must be non-negative" }
        require(strokes.isNotEmpty()) { "A signature needs at least one stroke" }
        require(strokes.all { it.size >= 2 }) { "Each signature stroke needs at least two points" }
        require(strokes.flatten().all { it.x in 0f..1f && it.y in 0f..1f }) {
            "Signature points must be normalized"
        }
    }
}

enum class CompressQuality {
    LOW,
    MEDIUM,
    HIGH,
}

enum class ConversionFormat {
    PNG,
    JPEG,
    WORD,
}
