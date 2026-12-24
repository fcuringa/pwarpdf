package app.privatepdf.ui.scan

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.privatepdf.data.PdfRepository
import app.privatepdf.data.PlatformActions
import app.privatepdf.data.model.ImageInput
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.data.model.ScanFilter
import app.privatepdf.ui.components.AppScaffold
import app.privatepdf.ui.components.OperationStatus
import app.privatepdf.ui.components.PrimaryButton
import app.privatepdf.ui.components.SectionTitle
import app.privatepdf.ui.components.SecondaryButton
import app.privatepdf.ui.components.decodeImage
import app.privatepdf.ui.components.rememberOperationRunner
import app.privatepdf.ui.tools.ResultDocuments
import app.privatepdf.ui.tools.exportDocument
import app.privatepdf.ui.tools.shareDocument

@Composable
fun ScanScreen(
    repository: PdfRepository,
    actions: PlatformActions,
    onBack: () -> Unit,
    onOpenDocument: (PdfDocument) -> Unit,
) {
    val runner = rememberOperationRunner()
    var images by remember { mutableStateOf<List<ImageInput>>(emptyList()) }
    var filter by remember { mutableStateOf(ScanFilter.AUTO) }
    var outputName by remember { mutableStateOf("Scan.pdf") }
    var result by remember { mutableStateOf<PdfDocument?>(null) }
    AppScaffold(
        title = "Scan & Review",
        currentRoute = "scan",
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
        ) {
            Text("Capture multiple pages with native edge detection, review the batch, then save a local PDF.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(
                    text = "Open scanner",
                    onClick = {
                        runner.launch {
                            val scanned = actions.scanDocuments()
                            images = images + scanned
                            result = null
                        }
                    },
                    enabled = !runner.isRunning,
                )
                SecondaryButton(
                    text = "Import images",
                    onClick = {
                        runner.launch {
                            val picked = actions.pickImages()
                            images = images + picked.map { ImageInput(it.name, it.bytes, filter) }
                            result = null
                        }
                    },
                    enabled = !runner.isRunning,
                )
            }
            SectionTitle("Enhancement filter")
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ScanFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = {
                            filter = option
                            images = images.map { it.copy(filter = option) }
                        },
                        label = {
                            Text(
                                option.name.lowercase().split('_').joinToString(" ") {
                                    it.replaceFirstChar { character -> character.uppercase() }
                                },
                            )
                        },
                    )
                }
            }
            if (images.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("No pages in this scan batch")
                    }
                }
            } else {
                SectionTitle("${images.size} pages")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(images) { image ->
                        val index = images.indexOf(image)
                        ScanThumbnail(
                            image = image,
                            position = index,
                            lastPosition = images.lastIndex,
                            onMoveLeft = {
                                if (index > 0) images = images.toMutableList().apply {
                                    add(index - 1, removeAt(index))
                                }
                            },
                            onMoveRight = {
                                if (index < images.lastIndex) images = images.toMutableList().apply {
                                    add(index + 1, removeAt(index))
                                }
                            },
                            onDelete = { images = images - image },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = outputName,
                onValueChange = { outputName = it },
                label = { Text("PDF name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OperationStatus(runner)
            PrimaryButton(
                text = "Save ${images.size}-page PDF",
                onClick = {
                    runner.launch {
                        result = repository.createFromImages(
                            images.map { it.copy(filter = filter) },
                            outputName,
                        )
                    }
                },
                enabled = images.isNotEmpty() && !runner.isRunning,
                modifier = Modifier.fillMaxWidth(),
            )
            ResultDocuments(
                "Scanned PDF",
                listOfNotNull(result),
                onOpenDocument,
                { exportDocument(runner, repository, actions, it) },
                { shareDocument(runner, repository, actions, it) },
            )
        }
    }
}

@Composable
private fun ScanThumbnail(
    image: ImageInput,
    position: Int,
    lastPosition: Int,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onDelete: () -> Unit,
) {
    val bitmap = remember(image.bytes) { decodeImage(image.bytes) }
    Column(modifier = Modifier.width(128.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
            Box {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Scanned page ${position + 1}",
                    modifier = Modifier.size(128.dp, 160.dp),
                    contentScale = ContentScale.Crop,
                )
                IconButton(onClick = onDelete, modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Remove page")
                }
            }
        }
        Text("Page ${position + 1}", style = MaterialTheme.typography.labelMedium)
        Row {
            TextButton(onClick = onMoveLeft, enabled = position > 0) { Text("←") }
            TextButton(onClick = onMoveRight, enabled = position < lastPosition) { Text("→") }
        }
    }
}
