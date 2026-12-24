package app.privatepdf

import androidx.compose.ui.window.ComposeUIViewController
import app.privatepdf.data.IOSPresentation
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController {
    val controller = ComposeUIViewController { App() }
    IOSPresentation.rootViewController = controller
    return controller
}
