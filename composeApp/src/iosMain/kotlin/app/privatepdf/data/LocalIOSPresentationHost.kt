package app.privatepdf.data

import androidx.compose.runtime.CompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import app.privatepdf.dockit.presentation.IOSPresentationHost

val LocalIOSPresentationHost: CompositionLocal<IOSPresentationHost> =
    staticCompositionLocalOf {
        error("IOSPresentationHost is not provided")
    }
