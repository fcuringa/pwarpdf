package app.privatepdf.dockit.model

data class ScannedPage(
    val imageData: ByteArray,
    val pageIndex: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        other as ScannedPage
        return pageIndex == other.pageIndex
            && imageData.contentEquals(other.imageData)
    }

    override fun hashCode(): Int {
        var result = imageData.contentHashCode()
        result = 31 * result + pageIndex
        return result
    }
}
