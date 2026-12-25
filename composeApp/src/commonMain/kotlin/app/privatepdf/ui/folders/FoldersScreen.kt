package app.privatepdf.ui.folders

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.privatepdf.data.PdfRepository
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.data.model.PdfFolder
import app.privatepdf.ui.components.AppScaffold
import app.privatepdf.ui.components.DocumentRow
import app.privatepdf.ui.components.OperationStatus
import app.privatepdf.ui.components.PrimaryButton
import app.privatepdf.ui.components.rememberOperationRunner

@Composable
fun FoldersScreen(
    documents: List<PdfDocument>,
    folders: List<PdfFolder>,
    repository: PdfRepository,
    onNavigate: (String) -> Unit,
    onOpenDocument: (PdfDocument) -> Unit,
) {
    val runner = rememberOperationRunner()
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var newFolderName by remember { mutableStateOf("") }
    var documentToMove by remember { mutableStateOf<PdfDocument?>(null) }
    val visibleDocuments = documents.filter { it.folderId == selectedFolderId }
    AppScaffold(
        title = "Folders",
        currentRoute = "folders",
        onNavigate = onNavigate,
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("New folder") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                )
                PrimaryButton(
                    text = "Create",
                    onClick = {
                        runner.launch {
                            val folder = repository.createFolder(newFolderName)
                            selectedFolderId = folder.id
                            newFolderName = ""
                        }
                    },
                    enabled = newFolderName.isNotBlank() && !runner.isRunning,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedFolderId == null,
                    onClick = { selectedFolderId = null },
                    label = { Text("Unfiled") },
                )
                folders.forEach { folder ->
                    FilterChip(
                        selected = selectedFolderId == folder.id,
                        onClick = { selectedFolderId = folder.id },
                        label = { Text(folder.name) },
                    )
                }
            }
            selectedFolderId?.let { folderId ->
                TextButton(
                    onClick = {
                        runner.launch {
                            repository.deleteFolder(folderId)
                            selectedFolderId = null
                        }
                    },
                ) {
                    Text("Delete this folder (documents stay in the library)")
                }
            }
            OperationStatus(runner)
            if (visibleDocuments.isEmpty()) {
                Text("No documents in this folder")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(visibleDocuments, key = { it.id }) { document ->
                        DocumentRow(
                            document = document,
                            onClick = { onOpenDocument(document) },
                            trailing = {
                                IconButton(onClick = { documentToMove = document }) {
                                    Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = "Move to folder")
                                }
                            },
                        )
                    }
                }
            }
        }
        documentToMove?.let { document ->
            AlertDialog(
                onDismissRequest = { documentToMove = null },
                title = { Text("Move ${document.name}") },
                text = {
                    Column {
                        TextButton(
                            onClick = {
                                runner.launch {
                                    repository.moveToFolder(document.id, null)
                                    documentToMove = null
                                }
                            },
                        ) {
                            Text("Unfiled")
                        }
                        folders.forEach { folder ->
                            TextButton(
                                onClick = {
                                    runner.launch {
                                        repository.moveToFolder(document.id, folder.id)
                                        selectedFolderId = folder.id
                                        documentToMove = null
                                    }
                                },
                            ) {
                                Text(folder.name)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { documentToMove = null }) { Text("Cancel") }
                },
            )
        }
    }
}
