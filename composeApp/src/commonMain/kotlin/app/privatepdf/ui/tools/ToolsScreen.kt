package app.privatepdf.ui.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class PdfTool(
    val id: String,
    val name: String,
    val description: String,
    val icon: ImageVector,
)

val pdfTools = listOf(
    PdfTool("merge", "Merge", "Combine multiple PDFs into one", Icons.Outlined.Link),
    PdfTool("split", "Split", "Extract pages into separate files", Icons.Outlined.ContentCut),
    PdfTool("compress", "Compress", "Reduce file size", Icons.Outlined.Compress),
    PdfTool("convert", "Convert", "PDF to Word, JPG, PNG", Icons.Outlined.SyncAlt),
    PdfTool("sign", "Sign & Fill", "Add signatures and fill forms", Icons.Outlined.Draw),
    PdfTool("protect", "Protect", "Password and encrypt", Icons.Outlined.Lock),
    PdfTool("redact", "Redact", "Permanently remove sensitive info", Icons.Outlined.RemoveCircle),
    PdfTool("organize", "Organize", "Rotate, reorder, delete pages", Icons.Outlined.GridView),
)

@Composable
fun ToolsScreen(
    onToolClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Tools",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(pdfTools) { tool ->
                ToolCard(
                    tool = tool,
                    onClick = { onToolClick(tool.id) }
                )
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
            .height(120.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = tool.icon,
                contentDescription = tool.name,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Column {
                Text(
                    text = tool.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = tool.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}
