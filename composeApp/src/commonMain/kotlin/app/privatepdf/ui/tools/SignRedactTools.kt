package app.privatepdf.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import app.privatepdf.data.PdfRepository
import app.privatepdf.data.PlatformActions
import app.privatepdf.data.model.FormField
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.data.model.RedactionBox
import app.privatepdf.data.model.SignatureMark
import app.privatepdf.ui.components.DocumentMultiSelector
import app.privatepdf.ui.components.OperationStatus
import app.privatepdf.ui.components.PrimaryButton
import app.privatepdf.ui.components.SectionTitle
import app.privatepdf.ui.components.SecondaryButton
import app.privatepdf.ui.components.rememberOperationRunner
import kotlinx.coroutines.CancellationException

@Composable
fun SignTool(
    documents: List<PdfDocument>,
    repository: PdfRepository,
    actions: PlatformActions,
    onBack: () -> Unit,
    onOpenDocument: (PdfDocument) -> Unit,
) {
    val runner = rememberOperationRunner()
    val selection = rememberDocumentSelection(documents)
    val document = documents.firstOrNull { it.id == selection.value }
    var password by remember { mutableStateOf("") }
    val preview = rememberPagePreview(repository, document, password.ifBlank { null })
    var signatures by remember { mutableStateOf<List<SignatureMark>>(emptyList()) }
    var fields by remember { mutableStateOf<List<FormField>>(emptyList()) }
    var formValues by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var result by remember { mutableStateOf<PdfDocument?>(null) }
    LaunchedEffect(document?.id) {
        signatures = emptyList()
        formValues = emptyMap()
        result = null
    }
    LaunchedEffect(document?.id, password) {
        fields = emptyList()
        if (document != null) {
            try {
                fields = repository.formFields(document.id, password.ifBlank { null })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                fields = emptyList()
            }
        }
    }
    ToolPage("Sign & Fill", onBack) {
        Text("Draw directly on a page and fill any AcroForm fields. A signed copy is created; the original is preserved.")
        DocumentMultiSelector(
            documents = documents,
            selectedIds = setOfNotNull(selection.value),
            onToggle = { selection.value = it },
            singleChoice = true,
            height = 180.dp,
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("PDF password (if required)") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        if (document != null && document.pageCount > 0) {
            PageNavigator(preview, document.pageCount)
            preview.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            EditablePageCanvas(
                pageBytes = preview.bytes,
                pageIndex = preview.pageIndex,
                mode = PageEditMode.SIGNATURE,
                signatures = signatures,
                redactions = emptyList(),
                onAddSignature = { signatures = signatures + it },
                onAddRedaction = {},
            )
            Text("Drag on the page to add a signature stroke.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    text = "Undo stroke",
                    onClick = { signatures = signatures.dropLast(1) },
                    enabled = signatures.isNotEmpty(),
                )
                SecondaryButton(
                    text = "Clear signatures",
                    onClick = { signatures = emptyList() },
                    enabled = signatures.isNotEmpty(),
                )
            }
        }
        SectionTitle("Form fields")
        val editableFields = fields.filterNot { it.type == "Sig" }
        if (editableFields.isEmpty()) {
            Text("No fillable AcroForm fields were found. You can still add a signature.")
        }
        editableFields.forEach { field ->
            val value = formValues[field.name] ?: field.value
            if (field.type == "Btn") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(field.name)
                    Switch(
                        checked = value.equals("Yes", true) || value.equals("On", true) || value == "1",
                        onCheckedChange = { checked ->
                            formValues = formValues + (field.name to if (checked) "Yes" else "Off")
                        },
                    )
                }
            } else {
                OutlinedTextField(
                    value = value,
                    onValueChange = { formValues = formValues + (field.name to it) },
                    label = { Text(field.name) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        OperationStatus(runner)
        PrimaryButton(
            text = "Create signed copy",
            onClick = {
                runner.launch {
                    result = repository.signDocument(
                        requireNotNull(document).id,
                        signatures,
                        formValues.filterValues { it.isNotBlank() },
                        password.ifBlank { null },
                    )
                }
            },
            enabled = document != null && !runner.isRunning &&
                (signatures.isNotEmpty() || formValues.values.any { it.isNotBlank() }),
            modifier = Modifier.fillMaxWidth(),
        )
        ResultDocuments(
            "Signed document",
            listOfNotNull(result),
            onOpenDocument,
            { exportDocument(runner, repository, actions, it) },
            { shareDocument(runner, repository, actions, it) },
        )
    }
}

@Composable
fun RedactTool(
    documents: List<PdfDocument>,
    repository: PdfRepository,
    actions: PlatformActions,
    onBack: () -> Unit,
    onOpenDocument: (PdfDocument) -> Unit,
) {
    val runner = rememberOperationRunner()
    val selection = rememberDocumentSelection(documents)
    val document = documents.firstOrNull { it.id == selection.value }
    var password by remember { mutableStateOf("") }
    val preview = rememberPagePreview(repository, document, password.ifBlank { null })
    var redactions by remember { mutableStateOf<List<RedactionBox>>(emptyList()) }
    var result by remember { mutableStateOf<PdfDocument?>(null) }
    LaunchedEffect(document?.id) {
        redactions = emptyList()
        result = null
    }
    ToolPage("Redact PDF", onBack) {
        Text("Drag rectangles over sensitive content. Redacted pages are flattened into images so covered text and graphics are permanently removed.")
        Text(
            "Keep an unmodified backup. This operation cannot be undone after export.",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
        DocumentMultiSelector(
            documents = documents,
            selectedIds = setOfNotNull(selection.value),
            onToggle = { selection.value = it },
            singleChoice = true,
            height = 180.dp,
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("PDF password (if required)") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        if (document != null && document.pageCount > 0) {
            PageNavigator(preview, document.pageCount)
            preview.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            EditablePageCanvas(
                pageBytes = preview.bytes,
                pageIndex = preview.pageIndex,
                mode = PageEditMode.REDACTION,
                signatures = emptyList(),
                redactions = redactions,
                onAddSignature = {},
                onAddRedaction = { redactions = redactions + it },
            )
            Text("${redactions.size} redaction areas marked")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    text = "Undo area",
                    onClick = { redactions = redactions.dropLast(1) },
                    enabled = redactions.isNotEmpty(),
                )
                SecondaryButton(
                    text = "Clear areas",
                    onClick = { redactions = emptyList() },
                    enabled = redactions.isNotEmpty(),
                )
            }
        }
        OperationStatus(runner)
        PrimaryButton(
            text = "Apply permanent redactions",
            onClick = {
                runner.launch {
                    result = repository.redactDocument(
                        requireNotNull(document).id,
                        redactions,
                        password.ifBlank { null },
                    )
                }
            },
            enabled = document != null && redactions.isNotEmpty() && !runner.isRunning,
            modifier = Modifier.fillMaxWidth(),
        )
        ResultDocuments(
            "Redacted copy",
            listOfNotNull(result),
            onOpenDocument,
            { exportDocument(runner, repository, actions, it) },
            { shareDocument(runner, repository, actions, it) },
        )
    }
}
