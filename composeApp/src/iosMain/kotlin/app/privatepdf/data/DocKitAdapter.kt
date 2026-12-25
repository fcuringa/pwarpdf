package app.privatepdf.data

import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.ImageInput
import app.privatepdf.dockit.flows.DocumentFlowResult
import app.privatepdf.dockit.model.DocumentFile
import app.privatepdf.dockit.model.DocumentType
import app.privatepdf.dockit.model.ScannedPage

fun DocumentFile.toImportedFile(): ImportedFile = ImportedFile(
    name = name,
    bytes = bytes,
)

fun ConvertedFile.toDocumentFile(): DocumentFile = DocumentFile(
    name = name,
    mimeType = mimeType,
    bytes = bytes,
)

fun ScannedPage.toImageInput(): ImageInput = ImageInput(
    name = "scan-${pageIndex + 1}.jpg",
    bytes = imageData,
)

fun documentTypeForPdf(): Set<DocumentType> = setOf(DocumentType.PDF)

fun documentTypeForImage(): Set<DocumentType> = setOf(DocumentType.IMAGE)

fun <T> DocumentFlowResult<List<T>>.toListOrEmpty(
    map: (T) -> ImportedFile,
): List<ImportedFile> = when (this) {
    is DocumentFlowResult.Success -> value.map(map)
    is DocumentFlowResult.Cancelled -> emptyList()
    is DocumentFlowResult.Failure -> throw IllegalStateException(
        error.message ?: "Document flow failed",
        error,
    )
}

fun DocumentFlowResult<List<ScannedPage>>.toImageInputList(): List<ImageInput> =
    when (this) {
        is DocumentFlowResult.Success -> value.map { it.toImageInput() }
        is DocumentFlowResult.Cancelled -> emptyList()
        is DocumentFlowResult.Failure -> throw IllegalStateException(
            error.message ?: "Scan failed",
            error,
        )
    }

fun DocumentFlowResult<Unit>.toExportResult(
    successResult: ExportResult,
): ExportResult = when (this) {
    is DocumentFlowResult.Success -> successResult
    is DocumentFlowResult.Cancelled -> ExportResult.CANCELLED
    is DocumentFlowResult.Failure -> throw IllegalStateException(
        error.message ?: "Export failed",
        error,
    )
}
