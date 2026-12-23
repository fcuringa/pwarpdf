package app.privatepdf

import androidx.compose.runtime.Composable
import app.privatepdf.theme.PrivatePdfTheme
import app.privatepdf.navigation.NavGraph

@Composable
fun App() {
    PrivatePdfTheme {
        NavGraph()
    }
}
