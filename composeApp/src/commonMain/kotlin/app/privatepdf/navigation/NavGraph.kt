package app.privatepdf.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.privatepdf.ui.home.HomeScreen
import app.privatepdf.ui.tools.ToolsScreen

@Composable
fun NavGraph() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = "home"
    ) {
        composable("home") {
            HomeScreen(
                documents = emptyList(),
                onScanClick = { navController.navigate("scan") },
                onImportClick = { },
                onDocumentClick = { doc -> navController.navigate("viewer/${doc.id}") },
                onDocumentLongClick = { },
                onNavigateToTools = { navController.navigate("tools") },
                onNavigateToSettings = { navController.navigate("settings") }
            )
        }
        composable("tools") {
            ToolsScreen(
                onToolClick = { toolId -> navController.navigate("tool/$toolId") }
            )
        }
        composable("scan") {
            // TODO: ScanScreen
        }
        composable("viewer/{docId}") { backStackEntry ->
            // TODO: PdfViewerScreen
            val docId = backStackEntry.arguments?.getString("docId")
        }
        composable("settings") {
            // TODO: SettingsScreen
        }
        composable("tool/{toolId}") { backStackEntry ->
            // TODO: Tool-specific screens
            val toolId = backStackEntry.arguments?.getString("toolId")
        }
    }
}
