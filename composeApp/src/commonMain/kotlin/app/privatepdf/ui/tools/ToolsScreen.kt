package app.privatepdf.ui.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RemoveCircle
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.privatepdf.ui.components.AppScaffold

data class PdfTool(
    val id: String,
    val name: String,
    val description: String,
    val icon: ImageVector,
)

val pdfTools = listOf(
    PdfTool("merge", "Merge", "Combine multiple PDFs into one", Icons.Outlined.Link),
    PdfTool("split", "Split", "Extract page ranges into separate files", Icons.Outlined.ContentCut),
    PdfTool("compress", "Compress", "Reduce file size with image optimization", Icons.Outlined.Compress),
    PdfTool("convert", "Convert", "PDF to Word, JPG, PNG and images to PDF", Icons.Outlined.SyncAlt),
    PdfTool("sign", "Sign & Fill", "Draw signatures and fill form fields", Icons.Outlined.Draw),
    PdfTool("protect", "Protect", "Password and encrypt PDFs", Icons.Outlined.Lock),
    PdfTool("redact", "Redact", "Permanently remove sensitive information", Icons.Outlined.RemoveCircle),
    PdfTool("organize", "Organize", "Rotate, reorder, and delete pages", Icons.Outlined.GridView),
)

@Composable
fun ToolsScreen(
    onToolClick: (String) -> Unit,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    AppScaffold(
        title = "Tools",
        currentRoute = "tools",
        onNavigate = onNavigate,
        modifier = modifier,
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(pdfTools, key = { it.id }) { tool ->
                ToolCard(tool = tool, onClick = { onToolClick(tool.id) })
            }
        }
    }
}

@Composable
private fun ToolCard(
    tool: PdfTool,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(
                imageVector = tool.icon,
                contentDescription = tool.name,
                modifier = Modifier.size(30.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Column {
                Text(
                    text = tool.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = tool.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                )
            }
        }
    }
}
