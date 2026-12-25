package app.privatepdf.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.savedstate.read
import app.privatepdf.data.AppDependencies
import app.privatepdf.data.AppSettings
import app.privatepdf.data.DocumentLayout
import app.privatepdf.data.model.PdfDocument
import app.privatepdf.ui.components.MessageDialog
import app.privatepdf.ui.components.rememberOperationRunner
import app.privatepdf.ui.folders.FoldersScreen
import app.privatepdf.ui.home.HomeScreen
import app.privatepdf.ui.scan.ScanScreen
import app.privatepdf.ui.search.SearchScreen
import app.privatepdf.ui.settings.AboutScreen
import app.privatepdf.ui.settings.PrivacyCenterScreen
import app.privatepdf.ui.settings.SettingsScreen
import app.privatepdf.ui.tools.ToolFlowScreen
import app.privatepdf.ui.tools.ToolsScreen
import app.privatepdf.ui.tools.exportDocument
import app.privatepdf.ui.tools.shareDocument
import app.privatepdf.ui.viewer.ViewerScreen

@Composable
fun NavGraph(
    dependencies: AppDependencies,
    settings: AppSettings,
) {
    val navController = rememberNavController()
    val documents by dependencies.repository.observeDocuments().collectAsStateWithLifecycle(emptyList())
    val folders by dependencies.repository.observeFolders().collectAsStateWithLifecycle(emptyList())
    val runner = rememberOperationRunner()
    var actionDocument by remember { mutableStateOf<PdfDocument?>(null) }
    var renameDocument by remember { mutableStateOf<PdfDocument?>(null) }
    var deleteDocument by remember { mutableStateOf<PdfDocument?>(null) }
    var renameText by remember { mutableStateOf("") }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo("home") { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openDocument(document: PdfDocument, page: Int = 0) {
        navController.navigate("viewer/${document.id}?page=$page")
    }

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                documents = documents,
                layout = settings.documentLayout,
                onLayoutChange = { layout ->
                    runner.launch {
                        dependencies.settings.update { it.copy(documentLayout = layout) }
                    }
                },
                onScanClick = { navController.navigate("scan") },
                onImportClick = {
                    runner.launch {
                        dependencies.actions.pickDocuments().forEach { file ->
                            dependencies.repository.importDocumentBytes(file.bytes, file.name)
                        }
                    }
                },
                onDocumentClick = { openDocument(it) },
                onDocumentLongClick = { actionDocument = it },
                onNavigate = ::navigateTopLevel,
                onPrivacyClick = { navController.navigate("privacy") },
                onSettingsClick = { navController.navigate("settings") },
            )
        }
        composable("tools") {
            ToolsScreen(
                onToolClick = { toolId -> navController.navigate("tool/$toolId") },
                onNavigate = ::navigateTopLevel,
            )
        }
        composable("search") {
            SearchScreen(
                repository = dependencies.repository,
                onNavigate = ::navigateTopLevel,
                onOpenDocument = { document, page -> openDocument(document, page) },
            )
        }
        composable("folders") {
            FoldersScreen(
                documents = documents,
                folders = folders,
                repository = dependencies.repository,
                onNavigate = ::navigateTopLevel,
                onOpenDocument = { openDocument(it) },
            )
        }
        composable("settings") {
            SettingsScreen(
                settings = settings,
                documents = documents,
                settingsRepository = dependencies.settings,
                actions = dependencies.actions,
                onBack = { navController.popBackStack() },
                onNavigate = { route -> navController.navigate(route) },
            )
        }
        composable("privacy") {
            PrivacyCenterScreen(onBack = { navController.popBackStack() })
        }
        composable("about") {
            AboutScreen(
                actions = dependencies.actions,
                onBack = { navController.popBackStack() },
            )
        }
        composable("scan") {
            ScanScreen(
                repository = dependencies.repository,
                actions = dependencies.actions,
                onBack = { navController.popBackStack() },
                onOpenDocument = { openDocument(it) },
            )
        }
        composable(
            route = "viewer/{docId}?page={page}",
            arguments = listOf(
                navArgument("docId") { type = NavType.StringType },
                navArgument("page") {
                    type = NavType.IntType
                    defaultValue = 0
                },
            ),
        ) { entry ->
            ViewerScreen(
                documentId = entry.arguments?.read { getStringOrNull("docId") }.orEmpty(),
                repository = dependencies.repository,
                actions = dependencies.actions,
                onBack = { navController.popBackStack() },
                onOpenTool = { toolId, documentId ->
                    navController.navigate("tool/$toolId?docId=$documentId")
                },
                initialPage = entry.arguments?.read { getIntOrNull("page") } ?: 0,
            )
        }
        composable(
            route = "tool/{toolId}?docId={docId}",
            arguments = listOf(
                navArgument("toolId") { type = NavType.StringType },
                navArgument("docId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            ToolFlowScreen(
                toolId = entry.arguments?.read { getStringOrNull("toolId") }.orEmpty(),
                documents = documents,
                repository = dependencies.repository,
                actions = dependencies.actions,
                settings = settings,
                settingsRepository = dependencies.settings,
                onBack = { navController.popBackStack() },
                onOpenDocument = { openDocument(it) },
                initialDocumentId = entry.arguments?.read { getStringOrNull("docId") },
            )
        }
    }

    actionDocument?.let { document ->
        AlertDialog(
            onDismissRequest = { actionDocument = null },
            title = { Text(document.name) },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            renameText = document.name.removeSuffix(".pdf")
                            renameDocument = document
                            actionDocument = null
                        },
                    ) {
                        Text("Rename")
                    }
                    TextButton(
                        onClick = {
                            runner.launch {
                                dependencies.repository.setFavorite(document.id, !document.isFavorite)
                            }
                            actionDocument = null
                        },
                    ) {
                        Text(if (document.isFavorite) "Remove from favorites" else "Add to favorites")
                    }
                    TextButton(
                        onClick = {
                            exportDocument(runner, dependencies.repository, dependencies.actions, document)
                            actionDocument = null
                        },
                    ) {
                        Text("Export")
                    }
                    TextButton(
                        onClick = {
                            shareDocument(runner, dependencies.repository, dependencies.actions, document)
                            actionDocument = null
                        },
                    ) {
                        Text("Share")
                    }
                    TextButton(
                        onClick = {
                            deleteDocument = document
                            actionDocument = null
                        },
                    ) {
                        Text("Delete")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionDocument = null }) { Text("Close") }
            },
        )
    }

    renameDocument?.let { document ->
        AlertDialog(
            onDismissRequest = { renameDocument = null },
            title = { Text("Rename document") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        runner.launch {
                            dependencies.repository.renameDocument(document.id, renameText)
                            renameDocument = null
                        }
                    },
                    enabled = renameText.isNotBlank(),
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameDocument = null }) { Text("Cancel") }
            },
        )
    }

    deleteDocument?.let { document ->
        MessageDialog(
            title = "Delete document?",
            message = "${document.name} and its local metadata will be permanently deleted.",
            confirmText = "Delete",
            onConfirm = {
                runner.launch {
                    dependencies.repository.deleteDocument(document.id)
                    deleteDocument = null
                }
            },
            onDismiss = { deleteDocument = null },
        )
    }

    runner.errorMessage?.let { message ->
        MessageDialog(
            title = "Operation failed",
            message = message,
            onConfirm = { runner.clearError() },
            onDismiss = { runner.clearError() },
        )
    }
}
