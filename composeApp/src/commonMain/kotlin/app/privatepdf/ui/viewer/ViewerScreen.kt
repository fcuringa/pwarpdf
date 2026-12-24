@file:OptIn(kotlin.time.ExperimentalTime::class)

package app.privatepdf.ui.viewer

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.privatepdf.data.PdfRepository
import app.privatepdf.data.PlatformActions
import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.data.model.SearchResult
import app.privatepdf.ui.components.AppScaffold
import app.privatepdf.ui.components.OperationStatus
import app.privatepdf.ui.components.PrimaryButton
import app.privatepdf.ui.components.SecondaryButton
import app.privatepdf.ui.components.decodeImage
import app.privatepdf.ui.components.rememberOperationRunner
import app.privatepdf.ui.tools.PageNavigator
import app.privatepdf.ui.tools.rememberPagePreview
import com.slapps.cupertino.adaptive.AdaptiveIconButton
import com.slapps.cupertino.adaptive.ExperimentalAdaptiveApi

@OptIn(ExperimentalAdaptiveApi::class)
@Composable
fun ViewerScreen(
    documentId: String,
    repository: PdfRepository,
    actions: PlatformActions,
    onBack: () -> Unit,
    onOpenTool: (String, String) -> Unit,
    initialPage: Int = 0,
) {
    val runner = rememberOperationRunner()
    var document by remember { mutableStateOf<PdfDocument?>(null) }
    var password by remember { mutableStateOf("") }
    var zoom by remember { mutableStateOf(1f) }
    var query by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    val preview = rememberPagePreview(repository, document, password.ifBlank { null })
    LaunchedEffect(documentId, initialPage) {
        document = repository.getDocument(documentId)
        preview.pageIndex = initialPage.coerceAtLeast(0)
    }
    val current = document
    AppScaffold(
        title = current?.name ?: "PDF Viewer",
        currentRoute = "viewer",
        onNavigate = {},
        onBack = onBack,
        showBottomNavigation = false,
        actions = {
            if (current != null) {
                AdaptiveIconButton(
                    onClick = {
                        runner.launch {
                            repository.setFavorite(current.id, !current.isFavorite)
                            document = current.copy(isFavorite = !current.isFavorite)
                        }
                    },
                ) {
                    Icon(
                        if (current.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Favorite",
                    )
                }
                AdaptiveIconButton(
                    onClick = {
                        runner.launch {
                            val bytes = repository.readDocument(current.id)
                            actions.shareFile(ConvertedFile(current.name, bytes, "application/pdf"))
                        }
                    },
                ) {
                    Icon(Icons.Filled.Share, contentDescription = "Share")
                }
            }
        },
    ) { padding ->
        if (current == null) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@AppScaffold
        }
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (current.isProtected) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Document password") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    singleLine = true,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Find in document") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                )
                SecondaryButton(
                    text = "Find",
                    onClick = {
                        runner.launch {
                            searchResults = repository.search(query).filter { it.document.id == current.id }
                        }
                    },
                    enabled = query.trim().length >= 2 && !runner.isRunning,
                )
            }
            if (searchResults.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    TextButton(
                        onClick = {
                            preview.pageIndex = searchResults.first().pageIndex
                            searchResults = emptyList()
                        },
                    ) {
                        Text("${searchResults.size} matches • Go to page ${searchResults.first().pageIndex + 1}")
                    }
                }
            }
            if (current.pageCount > 0) {
                PageNavigator(
                    state = preview,
                    pageCount = current.pageCount,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            preview.errorMessage?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(8.dp),
            ) {
                val availableWidth = maxWidth
                val bitmap = remember(preview.bytes) { preview.bytes?.let { decodeImage(it) } }
                if (bitmap == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(rememberScrollState())
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = "Page ${preview.pageIndex + 1}",
                            modifier = Modifier
                                .width(availableWidth * zoom)
                                .aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat()),
                            contentScale = ContentScale.FillBounds,
                        )
                    }
                }
            }
            OperationStatus(runner, modifier = Modifier.padding(horizontal = 16.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { zoom = (zoom - 0.25f).coerceAtLeast(1f) }) { Text("−") }
                Text("${(zoom * 100).toInt()}%")
                TextButton(onClick = { zoom = (zoom + 0.25f).coerceAtMost(4f) }) { Text("+") }
                TextButton(onClick = { onOpenTool("sign", current.id) }) { Text("Sign") }
                TextButton(onClick = { onOpenTool("redact", current.id) }) { Text("Redact") }
                TextButton(
                    onClick = {
                        runner.launch {
                            val bytes = repository.readDocument(current.id)
                            actions.exportFile(ConvertedFile(current.name, bytes, "application/pdf"))
                        }
                    },
                ) {
                    Text("Export")
                }
            }
        }
    }
}
