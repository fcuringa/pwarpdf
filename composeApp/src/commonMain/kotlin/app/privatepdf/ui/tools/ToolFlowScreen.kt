package app.privatepdf.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.privatepdf.data.AppSettings
import app.privatepdf.data.PdfRepository
import app.privatepdf.data.PlatformActions
import app.privatepdf.data.SettingsRepository
import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.ui.components.AppScaffold
import app.privatepdf.ui.components.SectionTitle

@Composable
fun ToolFlowScreen(
    toolId: String,
    documents: List<PdfDocument>,
    repository: PdfRepository,
    actions: PlatformActions,
    settings: AppSettings,
    settingsRepository: SettingsRepository,
    onBack: () -> Unit,
    onOpenDocument: (PdfDocument) -> Unit,
    initialDocumentId: String? = null,
) {
    val orderedDocuments = remember(documents, initialDocumentId) {
        if (initialDocumentId == null) documents
        else documents.sortedByDescending { it.id == initialDocumentId }
    }
    when (toolId) {
        "merge" -> MergeTool(orderedDocuments, repository, actions, onBack, onOpenDocument)
        "split" -> SplitTool(orderedDocuments, repository, actions, onBack, onOpenDocument)
        "compress" -> CompressTool(orderedDocuments, repository, actions, onBack, onOpenDocument)
        "convert" -> ConvertTool(
            orderedDocuments,
            repository,
            actions,
            settings,
            settingsRepository,
            onBack,
            onOpenDocument,
        )
        "sign" -> SignTool(orderedDocuments, repository, actions, onBack, onOpenDocument)
        "protect" -> ProtectTool(orderedDocuments, repository, actions, onBack, onOpenDocument)
        "redact" -> RedactTool(orderedDocuments, repository, actions, onBack, onOpenDocument)
        "organize" -> OrganizeTool(orderedDocuments, repository, actions, onBack, onOpenDocument)
        else -> ToolPage("Unknown tool", onBack) {
            Text("This tool is not available.", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
fun ToolPage(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    AppScaffold(
        title = title,
        currentRoute = "tools",
        onNavigate = {},
        onBack = onBack,
        showBottomNavigation = false,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun ResultDocuments(
    title: String,
    documents: List<PdfDocument>,
    onOpen: (PdfDocument) -> Unit,
    onExport: (PdfDocument) -> Unit,
    onShare: (PdfDocument) -> Unit,
) {
    if (documents.isEmpty()) return
    SectionTitle(title)
    documents.forEach { document ->
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(document.name, fontWeight = FontWeight.SemiBold)
                Text(
                    "${document.pageCount} pages • ${document.sizeBytes} bytes",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row {
                    TextButton(onClick = { onOpen(document) }) { Text("Open") }
                    TextButton(onClick = { onExport(document) }) { Text("Export") }
                    TextButton(onClick = { onShare(document) }) { Text("Share") }
                }
            }
        }
    }
}

@Composable
fun ResultFiles(
    files: List<ConvertedFile>,
    onExport: (ConvertedFile) -> Unit,
    onShare: (ConvertedFile) -> Unit,
) {
    if (files.isEmpty()) return
    SectionTitle("Converted files")
    files.forEach { file ->
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(file.name, fontWeight = FontWeight.SemiBold)
                Text("${file.bytes.size} bytes", style = MaterialTheme.typography.bodySmall)
                Row {
                    TextButton(onClick = { onExport(file) }) { Text("Export") }
                    TextButton(onClick = { onShare(file) }) { Text("Share") }
                }
            }
        }
    }
}
