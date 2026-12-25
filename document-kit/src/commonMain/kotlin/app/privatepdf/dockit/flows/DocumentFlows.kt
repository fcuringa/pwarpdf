package app.privatepdf.dockit.flows

import app.privatepdf.dockit.model.DocumentFile
import app.privatepdf.dockit.model.DocumentType
import app.privatepdf.dockit.model.ScannedPage

interface DocumentFlows {
    suspend fun pickDocuments(
        types: Set<DocumentType>,
        allowMultiple: Boolean,
    ): DocumentFlowResult<List<DocumentFile>>

    suspend fun exportDocument(file: DocumentFile): DocumentFlowResult<Unit>

    suspend fun shareDocument(file: DocumentFile): DocumentFlowResult<Unit>

    suspend fun scanDocuments(): DocumentFlowResult<List<ScannedPage>>
}
