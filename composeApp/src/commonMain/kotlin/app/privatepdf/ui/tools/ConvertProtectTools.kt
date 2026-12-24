@file:OptIn(kotlin.time.ExperimentalTime::class)

package app.privatepdf.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.privatepdf.data.AppSettings
import app.privatepdf.data.PdfRepository
import app.privatepdf.data.PlatformActions
import app.privatepdf.data.PurchaseResult
import app.privatepdf.data.SettingsRepository
import app.privatepdf.data.model.ConversionFormat
import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.ImageInput
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.data.model.ProtectionOptions
import app.privatepdf.ui.components.OperationStatus
import app.privatepdf.ui.components.PrimaryButton
import app.privatepdf.ui.components.SectionTitle
import app.privatepdf.ui.components.SecondaryButton
import app.privatepdf.ui.components.rememberOperationRunner

@Composable
fun ConvertTool(
    documents: List<PdfDocument>,
    repository: PdfRepository,
    actions: PlatformActions,
    settings: AppSettings,
    settingsRepository: SettingsRepository,
    onBack: () -> Unit,
    onOpenDocument: (PdfDocument) -> Unit,
) {
    val runner = rememberOperationRunner()
    val selection = rememberDocumentSelection(documents)
    val document = documents.firstOrNull { it.id == selection.value }
    var format by remember { mutableStateOf(ConversionFormat.PNG) }
    var password by remember { mutableStateOf("") }
    var files by remember { mutableStateOf<List<ConvertedFile>>(emptyList()) }
    var createdDocuments by remember { mutableStateOf<List<PdfDocument>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(document?.id) {
        files = emptyList()
        createdDocuments = emptyList()
        message = null
    }
    ToolPage("Convert", onBack) {
        Text("Convert PDF pages to images or extract text into a Word-compatible DOCX file.")
        app.privatepdf.ui.components.DocumentMultiSelector(
            documents = documents,
            selectedIds = setOfNotNull(selection.value),
            onToggle = { selection.value = it },
            singleChoice = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ConversionFormat.entries.forEach { option ->
                FilterChip(
                    selected = format == option,
                    onClick = { format = option },
                    label = { Text(option.name) },
                )
            }
        }
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("PDF password (if required)") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        if (!settings.proUnlocked) {
            Text(
                "Free conversion usage: ${settings.conversionsToday}/3 today",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        OperationStatus(runner)
        PrimaryButton(
            text = "Convert to ${format.name}",
            onClick = {
                runner.launch {
                    check(settingsRepository.canConvert()) {
                        "Daily free conversion limit reached. Upgrade to Pro for unlimited conversions."
                    }
                    val current = requireNotNull(document) { "Select a document" }
                    files = repository.convertDocument(
                        current.id,
                        format,
                        password.ifBlank { null },
                    )
                    val remaining = settingsRepository.recordConversion()
                    message = when {
                        settings.proUnlocked -> "Conversion complete • Pro includes unlimited conversions"
                        remaining > 0 -> "$remaining free conversions remaining today"
                        else -> "Free limit reached. Pro includes unlimited conversions and batch operations."
                    }
                }
            },
            enabled = document != null && !runner.isRunning,
            modifier = Modifier.fillMaxWidth(),
        )
        ResultFiles(
            files,
            { exportConvertedFile(runner, actions, it) },
            { shareConvertedFile(runner, actions, it) },
        )
        SectionTitle("Images to PDF")
        Text("Choose PNG or JPEG images. Each image becomes one page in a new local PDF.")
        SecondaryButton(
            text = "Choose images and create PDF",
            onClick = {
                runner.launch {
                    check(settingsRepository.canConvert()) {
                        "Daily free conversion limit reached. Upgrade to Pro for unlimited conversions."
                    }
                    val picked = actions.pickImages()
                    if (picked.isNotEmpty()) {
                        val name = picked.first().name.substringBeforeLast('.') + "-pdf.pdf"
                        createdDocuments = listOf(
                            repository.createFromImages(
                                picked.map { ImageInput(it.name, it.bytes) },
                                name,
                            ),
                        )
                        settingsRepository.recordConversion()
                        files = emptyList()
                        message = "PDF created from ${picked.size} images"
                    }
                }
            },
            enabled = !runner.isRunning,
            modifier = Modifier.fillMaxWidth(),
        )
        ResultDocuments(
            "Created PDF",
            createdDocuments,
            onOpenDocument,
            { exportDocument(runner, repository, actions, it) },
            { shareDocument(runner, repository, actions, it) },
        )
        if (!settings.proUnlocked) {
            SectionTitle("PwarPdf Pro")
            Text("$9.99 one-time purchase. No subscription, account, or tracking.")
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
                    enabled = !runner.isRunning,
                )
                SecondaryButton(
                    text = "Restore",
                    onClick = {
                        runner.launch {
                            val restored = actions.restorePurchases()
                            settingsRepository.setProUnlocked(restored)
                            message = if (restored) "Purchase restored" else "No purchase to restore"
                        }
                    },
                    enabled = !runner.isRunning,
                )
            }
        }
    }
}

@Composable
fun ProtectTool(
    documents: List<PdfDocument>,
    repository: PdfRepository,
    actions: PlatformActions,
    onBack: () -> Unit,
    onOpenDocument: (PdfDocument) -> Unit,
) {
    val runner = rememberOperationRunner()
    val selection = rememberDocumentSelection(documents)
    val document = documents.firstOrNull { it.id == selection.value }
    var userPassword by remember { mutableStateOf("") }
    var ownerPassword by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var allowPrinting by remember { mutableStateOf(true) }
    var allowCopying by remember { mutableStateOf(false) }
    var allowEditing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<PdfDocument?>(null) }
    LaunchedEffect(document?.id) { result = null }
    ToolPage("Protect PDF", onBack) {
        Text("Encrypt a copy with a user password and a separate owner password. Passwords are never saved by PwarPdf.")
        app.privatepdf.ui.components.DocumentMultiSelector(
            documents = documents,
            selectedIds = setOfNotNull(selection.value),
            onToggle = { selection.value = it },
            singleChoice = true,
        )
        OutlinedTextField(
            value = userPassword,
            onValueChange = { userPassword = it },
            label = { Text("User password") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = confirmation,
            onValueChange = { confirmation = it },
            label = { Text("Confirm user password") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = ownerPassword,
            onValueChange = { ownerPassword = it },
            label = { Text("Owner password") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        PermissionSwitch("Allow printing", allowPrinting) { allowPrinting = it }
        PermissionSwitch("Allow copying text", allowCopying) { allowCopying = it }
        PermissionSwitch("Allow editing", allowEditing) { allowEditing = it }
        OperationStatus(runner)
        PrimaryButton(
            text = "Encrypt copy",
            onClick = {
                runner.launch {
                    require(userPassword == confirmation) { "User passwords do not match" }
                    result = repository.protectDocument(
                        requireNotNull(document).id,
                        ProtectionOptions(
                            userPassword = userPassword,
                            ownerPassword = ownerPassword,
                            allowPrinting = allowPrinting,
                            allowCopying = allowCopying,
                            allowEditing = allowEditing,
                        ),
                    )
                    userPassword = ""
                    ownerPassword = ""
                    confirmation = ""
                }
            },
            enabled = document != null && !runner.isRunning,
            modifier = Modifier.fillMaxWidth(),
        )
        ResultDocuments(
            "Protected copy",
            listOfNotNull(result),
            onOpenDocument,
            { exportDocument(runner, repository, actions, it) },
            { shareDocument(runner, repository, actions, it) },
        )
    }
}

@Composable
private fun PermissionSwitch(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
