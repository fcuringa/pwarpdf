package app.privatepdf.ui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.privatepdf.data.AccentColor
import app.privatepdf.data.AppSettings
import app.privatepdf.data.DocumentLayout
import app.privatepdf.data.PurchaseResult
import app.privatepdf.data.SettingsRepository
import app.privatepdf.data.StorageManager
import app.privatepdf.data.ThemeMode
import app.privatepdf.data.PlatformActions
import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.ui.components.AppScaffold
import app.privatepdf.ui.components.OperationStatus
import app.privatepdf.ui.components.PrimaryButton
import app.privatepdf.ui.components.SectionTitle
import app.privatepdf.ui.components.SecondaryButton
import app.privatepdf.ui.components.formatBytes
import app.privatepdf.ui.components.rememberOperationRunner

@Composable
fun SettingsScreen(
    settings: AppSettings,
    documents: List<PdfDocument>,
    settingsRepository: SettingsRepository,
    actions: PlatformActions,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    val runner = rememberOperationRunner()
    val storage = remember { StorageManager() }
    var cacheSize by remember { mutableStateOf(0L) }
    var message by remember { mutableStateOf<String?>(null) }
    fun refreshCache() {
        runner.launch { cacheSize = storage.cacheSizeBytes() }
    }
    LaunchedEffect(Unit) { cacheSize = storage.cacheSizeBytes() }
    AppScaffold(
        title = "Settings",
        currentRoute = "settings",
        onNavigate = onNavigate,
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
            SectionTitle("Appearance")
            Text("Theme", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { runner.launch { settingsRepository.update { it.copy(themeMode = mode) } } },
                        label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }
            Text("Accent color", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AccentColor.entries.forEach { accent ->
                    FilterChip(
                        selected = settings.accentColor == accent,
                        onClick = {
                            if (accent == AccentColor.PLATFORM || settings.proUnlocked) {
                                runner.launch { settingsRepository.update { it.copy(accentColor = accent) } }
                            } else {
                                message = "Custom accent colors are included with Pro"
                            }
                        },
                        label = { Text(accent.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }
            Text("Document layout", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DocumentLayout.entries.forEach { layout ->
                    FilterChip(
                        selected = settings.documentLayout == layout,
                        onClick = { runner.launch { settingsRepository.update { it.copy(documentLayout = layout) } } },
                        label = { Text(layout.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }
            HorizontalDivider()
            SectionTitle("Storage")
            Text("${documents.size} documents • ${formatBytes(documents.sumOf { it.sizeBytes })}")
            Text("Cache: ${formatBytes(cacheSize)}")
            Text("Cache limit: ${formatBytes(settings.cacheLimitBytes)}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(64L, 256L, 512L).forEach { megabytes ->
                    FilterChip(
                        selected = settings.cacheLimitBytes == megabytes * 1024 * 1024,
                        onClick = {
                            runner.launch {
                                settingsRepository.update {
                                    it.copy(cacheLimitBytes = megabytes * 1024 * 1024)
                                }
                            }
                        },
                        label = { Text("${megabytes} MB") },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    text = "Clear cache",
                    onClick = {
                        runner.launch {
                            val cleared = storage.clearCache()
                            cacheSize = storage.cacheSizeBytes()
                            message = "Cleared ${formatBytes(cleared)} of cached data"
                        }
                    },
                    enabled = !runner.isRunning,
                )
                SecondaryButton(
                    text = "Export document list",
                    onClick = {
                        runner.launch {
                            val csv = buildString {
                                appendLine("name,pages,size_bytes,favorite,folder_id")
                                documents.forEach { document ->
                                    appendLine(
                                        listOf(
                                            document.name.csv(),
                                            document.pageCount.toString(),
                                            document.sizeBytes.toString(),
                                            document.isFavorite.toString(),
                                            document.folderId.orEmpty().csv(),
                                        ).joinToString(","),
                                    )
                                }
                            }
                            actions.exportFile(
                                ConvertedFile("pwarpdf-documents.csv", csv.encodeToByteArray(), "text/csv"),
                            )
                        }
                    },
                )
            }
            HorizontalDivider()
            SectionTitle("Privacy & open source")
            SettingsLink("Privacy Center") { onNavigate("privacy") }
            SettingsLink("About & Open Source") { onNavigate("about") }
            HorizontalDivider()
            SectionTitle("PwarPdf Pro")
            if (settings.proUnlocked) {
                Text("Pro is active • $9.99 one-time purchase • No subscription")
            } else {
                Text("Unlimited conversions, batch operations, custom accents, and priority support for $9.99 once.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(
                        text = "Upgrade once",
                        onClick = {
                            runner.launch {
                                when (val result = actions.purchasePro()) {
                                    PurchaseResult.Success -> {
                                        settingsRepository.setProUnlocked(true)
                                        message = "Pro is active on this device"
                                    }
                                    PurchaseResult.Cancelled -> message = "Purchase cancelled"
                                    is PurchaseResult.Error -> message = result.message
                                }
                            }
                        },
                    )
                    SecondaryButton(
                        text = "Restore purchase",
                        onClick = {
                            runner.launch {
                                val restored = actions.restorePurchases()
                                settingsRepository.setProUnlocked(restored)
                                message = if (restored) "Purchase restored" else "No purchase to restore"
                            }
                        },
                    )
                }
            }
            message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            OperationStatus(runner)
            Text(
                "PwarPdf 1.0.0 • Apache 2.0",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsLink(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Text(label, modifier = Modifier.padding(16.dp), fontWeight = FontWeight.Medium)
    }
}

private fun String.csv(): String = "\"${replace("\"", "\"\"")}\""
