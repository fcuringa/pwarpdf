package app.privatepdf

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.privatepdf.data.AppSettings
import app.privatepdf.data.rememberAppDependencies
import app.privatepdf.navigation.NavGraph
import app.privatepdf.theme.PrivatePdfTheme
import app.privatepdf.ui.onboarding.OnboardingScreen
import kotlinx.coroutines.launch

@Composable
fun App() {
    val dependencies = rememberAppDependencies()
    val settings by dependencies.settings.observeSettings().collectAsStateWithLifecycle<AppSettings?>(null)
    val scope = rememberCoroutineScope()
    PrivatePdfTheme(
        settings = settings ?: AppSettings(),
        platform = dependencies.platform,
    ) {
        when (val current = settings) {
            null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> {
                if (current.onboardingComplete) {
                    NavGraph(dependencies, current)
                } else {
                    OnboardingScreen(
                        onComplete = { scope.launch { dependencies.settings.completeOnboarding() } },
                    )
                }
            }
        }
    }
}
