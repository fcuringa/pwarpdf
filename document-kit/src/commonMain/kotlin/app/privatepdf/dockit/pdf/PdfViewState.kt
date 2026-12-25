package app.privatepdf.dockit.pdf

data class PdfViewState(
    val currentPage: Int = 0,
    val password: String? = null,
    val singlePage: Boolean = false,
    val horizontalScrolling: Boolean = false,
    val autoScale: Boolean = true,
)
