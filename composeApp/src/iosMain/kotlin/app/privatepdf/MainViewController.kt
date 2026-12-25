package app.privatepdf

import androidx.compose.ui.window.ComposeUIViewController
import app.privatepdf.data.IOSDocumentKitHost
import app.privatepdf.dockit.presentation.IOSPresentationHost
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController {
    val host = IOSPresentationHost()
    IOSDocumentKitHost.initialize(host)
    val controller = ComposeUIViewController { App() }
    host.attach(controller)
    return controller
}
