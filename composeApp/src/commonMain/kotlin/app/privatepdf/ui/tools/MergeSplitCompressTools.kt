package app.privatepdf.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.privatepdf.data.PdfRepository
import app.privatepdf.data.PlatformActions
import app.privatepdf.data.model.CompressQuality
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.data.parsePageRanges
import app.privatepdf.ui.components.DocumentMultiSelector
import app.privatepdf.ui.components.OperationRunner
import app.privatepdf.ui.components.OperationStatus
import app.privatepdf.ui.components.PrimaryButton
import app.privatepdf.ui.components.SectionTitle
import app.privatepdf.ui.components.rememberOperationRunner

@Composable
fun MergeTool(
    documents: List<PdfDocument>,
    repository: PdfRepository,
    actions: PlatformActions,
    onBack: () -> Unit,
    onOpenDocument: (PdfDocument) -> Unit,
) {
    val runner = rememberOperationRunner()
    var selectedIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var outputName by remember { mutableStateOf("Merged.pdf") }
    var results by remember { mutableStateOf<List<PdfDocument>>(emptyList()) }
    ToolPage("Merge PDFs", onBack) {
        Text("Select PDFs in the order they should be merged.")
        DocumentMultiSelector(
            documents = documents,
            selectedIds = selectedIds.toSet(),
            onToggle = { id ->
                selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
                results = emptyList()
            },
        )
        if (selectedIds.size > 1) {
            Text("Merge order: ${selectedIds.mapIndexed { index, id ->
                "${index + 1}. ${documents.firstOrNull { it.id == id }?.name ?: "Missing document"}"
            }.joinToString("  →  ")}", style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(
            value = outputName,
            onValueChange = { outputName = it },
            label = { Text("Output name") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OperationStatus(runner)
        PrimaryButton(
            text = "Merge ${selectedIds.size} documents",
            onClick = {
                runner.launch {
                    results = listOf(repository.mergeDocuments(selectedIds, outputName))
                }
            },
            enabled = selectedIds.size >= 2 && !runner.isRunning,
            modifier = Modifier.fillMaxWidth(),
        )
        ResultDocuments(
            "Merged document",
            results,
            onOpenDocument,
            { exportDocument(runner, repository, actions, it) },
            { shareDocument(runner, repository, actions, it) },
        )
    }
}

@Composable
fun SplitTool(
    documents: List<PdfDocument>,
    repository: PdfRepository,
    actions: PlatformActions,
    onBack: () -> Unit,
    onOpenDocument: (PdfDocument) -> Unit,
) {
    val runner = rememberOperationRunner()
    val selection = rememberDocumentSelection(documents)
    val document = documents.firstOrNull { it.id == selection.value }
    var rangesText by remember { mutableStateOf("1") }
    var baseName by remember { mutableStateOf("Split") }
    var results by remember { mutableStateOf<List<PdfDocument>>(emptyList()) }
    LaunchedEffect(document?.id) {
        results = emptyList()
        if (document != null && rangesText.isBlank()) rangesText = "1"
    }
    ToolPage("Split PDF", onBack) {
        Text("Choose one document and enter 1-based pages or ranges, for example 1-3,5,8-10.")
        DocumentMultiSelector(
            documents = documents,
            selectedIds = setOfNotNull(selection.value),
            onToggle = { selection.value = it },
            singleChoice = true,
        )
        OutlinedTextField(
            value = rangesText,
            onValueChange = { rangesText = it },
            label = { Text("Pages or ranges") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = baseName,
            onValueChange = { baseName = it },
            label = { Text("Output base name") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OperationStatus(runner)
        PrimaryButton(
            text = "Split document",
            onClick = {
                runner.launch {
                    val current = requireNotNull(document) { "Select a document" }
                    val ranges = parsePageRanges(rangesText, current.pageCount)
                    val cleanBase = baseName.trim().removeSuffix(".pdf").ifBlank { "Split" }
                    results = repository.splitDocument(
                        current.id,
                        ranges,
                        ranges.mapIndexed { index, _ -> "$cleanBase-part-${index + 1}.pdf" },
                    )
                }
            },
            enabled = document != null && !runner.isRunning,
            modifier = Modifier.fillMaxWidth(),
        )
        ResultDocuments(
            "Split documents",
            results,
            onOpenDocument,
            { exportDocument(runner, repository, actions, it) },
            { shareDocument(runner, repository, actions, it) },
        )
    }
}

@Composable
fun CompressTool(
    documents: List<PdfDocument>,
    repository: PdfRepository,
    actions: PlatformActions,
    onBack: () -> Unit,
    onOpenDocument: (PdfDocument) -> Unit,
) {
    val runner = rememberOperationRunner()
    val selection = rememberDocumentSelection(documents)
    val document = documents.firstOrNull { it.id == selection.value }
    var quality by remember { mutableStateOf(CompressQuality.MEDIUM) }
    var result by remember { mutableStateOf<PdfDocument?>(null) }
    LaunchedEffect(document?.id) { result = null }
    ToolPage("Compress PDF", onBack) {
        Text("Compression rasterizes pages and optimizes images locally. Text on compressed pages becomes non-selectable.")
        DocumentMultiSelector(
            documents = documents,
            selectedIds = setOfNotNull(selection.value),
            onToggle = { selection.value = it },
            singleChoice = true,
        )
        SectionTitle("Output quality")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompressQuality.entries.forEach { option ->
                FilterChip(
                    selected = quality == option,
                    onClick = { quality = option },
                    label = { Text(option.name.lowercase().replaceFirstChar { it.uppercase() }) },
                )
            }
        }
        OperationStatus(runner)
        PrimaryButton(
            text = "Compress document",
            onClick = {
                runner.launch {
                    result = repository.compressDocument(requireNotNull(document).id, quality)
                }
            },
            enabled = document != null && !runner.isRunning,
            modifier = Modifier.fillMaxWidth(),
        )
        result?.let { compressed ->
            if (document != null) {
                Text(
                    "Size: ${document.sizeBytes} → ${compressed.sizeBytes} bytes",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        ResultDocuments(
            "Compressed document",
            listOfNotNull(result),
            onOpenDocument,
            { exportDocument(runner, repository, actions, it) },
            { shareDocument(runner, repository, actions, it) },
        )
    }
}

@Composable
fun rememberDocumentSelection(documents: List<PdfDocument>): MutableState<String?> {
    val selection = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(documents) {
        if (documents.none { it.id == selection.value }) {
            selection.value = documents.firstOrNull()?.id
        }
    }
    return selection
}
