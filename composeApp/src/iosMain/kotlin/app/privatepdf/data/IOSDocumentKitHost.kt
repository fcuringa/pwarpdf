package app.privatepdf.data

import app.privatepdf.dockit.presentation.IOSPresentationHost

object IOSDocumentKitHost {
    private var instance: IOSPresentationHost? = null

    val host: IOSPresentationHost
        get() = instance
            ?: error("IOSDocumentKitHost not initialized — call initialize() from MainViewController")

    val isInitialized: Boolean
        get() = instance != null

    fun initialize(host: IOSPresentationHost) {
        instance = host
    }
}
