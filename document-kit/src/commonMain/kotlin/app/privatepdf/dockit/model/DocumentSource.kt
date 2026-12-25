package app.privatepdf.dockit.model

sealed class DocumentSource {
    data class LocalFile(val path: String) : DocumentSource()
    data class LocalBytes(val bytes: ByteArray) : DocumentSource() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false
            other as LocalBytes
            return bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int = bytes.contentHashCode()
    }
}
