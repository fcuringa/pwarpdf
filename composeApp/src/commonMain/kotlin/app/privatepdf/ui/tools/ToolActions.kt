package app.privatepdf.ui.tools

import app.privatepdf.data.PdfRepository
import app.privatepdf.data.PlatformActions
import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.ui.components.OperationRunner

fun exportDocument(
    runner: OperationRunner,
    repository: PdfRepository,
    actions: PlatformActions,
    document: PdfDocument,
) {
    runner.launch {
        val bytes = repository.readDocument(document.id)
        actions.exportFile(ConvertedFile(document.name, bytes, "application/pdf"))
    }
}

fun shareDocument(
    runner: OperationRunner,
    repository: PdfRepository,
    actions: PlatformActions,
    document: PdfDocument,
) {
    runner.launch {
        val bytes = repository.readDocument(document.id)
        actions.shareFile(ConvertedFile(document.name, bytes, "application/pdf"))
    }
}

fun exportConvertedFile(
    runner: OperationRunner,
    actions: PlatformActions,
    file: ConvertedFile,
) {
    runner.launch { actions.exportFile(file) }
}

fun shareConvertedFile(
    runner: OperationRunner,
    actions: PlatformActions,
    file: ConvertedFile,
) {
    runner.launch { actions.shareFile(file) }
}
