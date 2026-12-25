package app.privatepdf

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.provides
import androidx.compose.ui.window.ComposeUIViewController
import app.privatepdf.data.LocalIOSPresentationHost
import app.privatepdf.dockit.presentation.IOSPresentationHost
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController {
    val host = IOSPresentationHost()
    val controller = ComposeUIViewController {
        CompositionLocalProvider(LocalIOSPresentationHost provides host) {
            App()
        }
    }
    host.attach(controller)
    return controller
}
