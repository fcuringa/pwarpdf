package app.privatepdf.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.privatepdf.data.PdfRepository
import app.privatepdf.data.PlatformActions
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.ui.components.DocumentMultiSelector
import app.privatepdf.ui.components.OperationStatus
import app.privatepdf.ui.components.PdfPageImage
import app.privatepdf.ui.components.PrimaryButton
import app.privatepdf.ui.components.SecondaryButton
import app.privatepdf.ui.components.rememberOperationRunner

private data class EditablePage(
    val sourceIndex: Int,
    val rotation: Int = 0,
)

@Composable
fun OrganizeTool(
    documents: List<PdfDocument>,
    repository: PdfRepository,
    actions: PlatformActions,
    onBack: () -> Unit,
    onOpenDocument: (PdfDocument) -> Unit,
) {
    val runner = rememberOperationRunner()
    val selection = rememberDocumentSelection(documents)
    val document = documents.firstOrNull { it.id == selection.value }
    var pages by remember { mutableStateOf<List<EditablePage>>(emptyList()) }
    var outputName by remember { mutableStateOf("Organized.pdf") }
    var result by remember { mutableStateOf<PdfDocument?>(null) }
    LaunchedEffect(document?.id) {
        pages = (0 until (document?.pageCount ?: 0)).map { EditablePage(it) }
        result = null
        if (document != null) outputName = document.name.removeSuffix(".pdf") + "-organized.pdf"
    }
    ToolPage("Organize pages", onBack) {
        Text("Reorder, rotate, or delete pages. The original PDF is preserved and a new copy is created.")
        DocumentMultiSelector(
            documents = documents,
            selectedIds = setOfNotNull(selection.value),
            onToggle = { selection.value = it },
            singleChoice = true,
            height = 180.dp,
        )
        if (document != null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(pages, key = { it.sourceIndex }) { page ->
                    val index = pages.indexOf(page)
                    OrganizePageRow(
                        repository = repository,
                        document = document,
                        page = page,
                        position = index,
                        lastPosition = pages.lastIndex,
                        onMoveUp = {
                            if (index > 0) pages = pages.toMutableList().apply {
                                add(index - 1, removeAt(index))
                            }
                        },
                        onMoveDown = {
                            if (index < pages.lastIndex) pages = pages.toMutableList().apply {
                                add(index + 1, removeAt(index))
                            }
                        },
                        onRotate = {
                            pages = pages.toMutableList().apply {
                                this[index] = page.copy(rotation = (page.rotation + 90) % 360)
                            }
                        },
                        onDelete = { pages = pages - page },
                    )
                }
            }
            if (pages.isEmpty()) {
                Text("All pages removed. Reset to restore them or choose another document.")
            }
            OutlinedTextField(
                value = outputName,
                onValueChange = { outputName = it },
                label = { Text("Output name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    text = "Reset pages",
                    onClick = {
                        pages = (0 until document.pageCount).map { EditablePage(it) }
                        result = null
                    },
                )
                PrimaryButton(
                    text = "Create organized copy",
                    onClick = {
                        runner.launch {
                            result = repository.organizeDocument(
                                document.id,
                                pages.map { it.sourceIndex },
                                pages.filter { it.rotation != 0 }.associate { it.sourceIndex to it.rotation },
                                outputName,
                            )
                        }
                    },
                    enabled = pages.isNotEmpty() && !runner.isRunning,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        OperationStatus(runner)
        ResultDocuments(
            "Organized document",
            listOfNotNull(result),
            onOpenDocument,
            { exportDocument(runner, repository, actions, it) },
            { shareDocument(runner, repository, actions, it) },
        )
    }
}

@Composable
private fun OrganizePageRow(
    repository: PdfRepository,
    document: PdfDocument,
    page: EditablePage,
    position: Int,
    lastPosition: Int,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRotate: () -> Unit,
    onDelete: () -> Unit,
) {
    var image by remember { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(document.id, page.sourceIndex) {
        image = runCatching { repository.renderPage(document.id, page.sourceIndex) }.getOrNull()
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PdfPageImage(
                bytes = image,
                contentDescription = "Page ${page.sourceIndex + 1}",
                modifier = Modifier.size(52.dp, 68.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text("Page ${page.sourceIndex + 1}", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Text("Position ${position + 1} • Rotation ${page.rotation}°", style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onMoveUp, enabled = position > 0) {
                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up")
            }
            IconButton(onClick = onMoveDown, enabled = position < lastPosition) {
                Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down")
            }
            IconButton(onClick = onRotate) {
                Icon(Icons.AutoMirrored.Outlined.RotateRight, contentDescription = "Rotate")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, contentDescription = "Delete page")
            }
        }
    }
}
