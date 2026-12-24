package app.privatepdf.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.privatepdf.data.PlatformActions
import app.privatepdf.ui.components.AppScaffold
import app.privatepdf.ui.components.OperationStatus
import app.privatepdf.ui.components.SectionTitle
import app.privatepdf.ui.components.rememberOperationRunner

@Composable
fun PrivacyCenterScreen(onBack: () -> Unit) {
    AppScaffold(
        title = "Privacy Center",
        currentRoute = "privacy",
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
            Text(
                "Your documents never leave your device.",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "PwarPdf is a mechanical, local-first PDF utility. It has no accounts, cloud sync, analytics, crash reporting, advertising SDKs, or AI processing.",
            )
            PrivacyItem(
                Icons.Outlined.Shield,
                "Local PDF processing",
                "Merge, split, organize, compress, convert, sign, encrypt, redact, render, and search run using on-device libraries and native frameworks.",
            )
            PrivacyItem(
                Icons.Outlined.Lock,
                "No network permission on Android",
                "The Android manifest does not request INTERNET or accessory network permissions. User-initiated system sharing and links are handled by other apps.",
            )
            PrivacyItem(
                Icons.Outlined.DocumentScanner,
                "Camera only when scanning",
                "Camera access is requested only for document capture. Images are processed locally and are not uploaded by PwarPdf.",
            )
            PrivacyItem(
                Icons.Outlined.Search,
                "Private search and OCR",
                "Text extraction and optical character recognition are performed on-device. Search queries are not logged or transmitted.",
            )
            PrivacyItem(
                Icons.Outlined.Delete,
                "Your deletion controls",
                "Deleting a document removes its local file and metadata. Clearing cache removes temporary share/render files. Uninstalling the app removes its private storage.",
            )
            HorizontalDivider()
            SectionTitle("Sensitive operations")
            Text(
                "Passwords are used only for the requested operation and are never written to library metadata. Protected copies use PDF standard encryption. Redaction flattens affected pages into images, permanently removing covered content; keep a backup of the original.",
            )
            Text(
                "System file pickers, share sheets, camera APIs, and app-store purchases are provided by the operating system. Their own privacy terms apply, but document contents are not sent to a PwarPdf server because no such server exists.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PrivacyItem(
    icon: ImageVector,
    title: String,
    description: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
fun AboutScreen(
    actions: PlatformActions,
    onBack: () -> Unit,
) {
    val runner = rememberOperationRunner()
    AppScaffold(
        title = "About & Open Source",
        currentRoute = "about",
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
            Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
            Text("PwarPdf 1.0.0", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Your documents. Your device. Nobody else.")
            Text(
                "Free and open-source software licensed under Apache License 2.0. The license includes a patent grant and permits commercial use with license notice preservation.",
            )
            OperationStatus(runner)
            SectionTitle("Source & license")
            AboutLink("PwarPdf on GitHub", "https://github.com/fcuringa/pwarpdf") {
                runner.launch { actions.openUrl(it) }
            }
            AboutLink("Apache License 2.0", "https://www.apache.org/licenses/LICENSE-2.0") {
                runner.launch { actions.openUrl(it) }
            }
            SectionTitle("Built with")
            AboutLink("Compose Multiplatform", "https://www.jetbrains.com/compose-multiplatform/") {
                runner.launch { actions.openUrl(it) }
            }
            AboutLink("Compose Cupertino", "https://github.com/schott12521/compose-cupertino") {
                runner.launch { actions.openUrl(it) }
            }
            AboutLink("Apache PDFBox", "https://pdfbox.apache.org/") {
                runner.launch { actions.openUrl(it) }
            }
            AboutLink("Okio", "https://square.github.io/okio/") {
                runner.launch { actions.openUrl(it) }
            }
            SectionTitle("Support")
            Text(
                if (runner.isRunning) "Opening link…"
                else "Pro includes priority support. Free community support is available through the GitHub issue tracker.",
                style = MaterialTheme.typography.bodySmall,
            )
            AboutLink("Community support", "https://github.com/fcuringa/pwarpdf/issues") {
                runner.launch { actions.openUrl(it) }
            }
        }
    }
}

@Composable
private fun AboutLink(
    label: String,
    url: String,
    onClick: (String) -> Unit,
) {
    Surface(
        onClick = { onClick(url) },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
            Text(url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
