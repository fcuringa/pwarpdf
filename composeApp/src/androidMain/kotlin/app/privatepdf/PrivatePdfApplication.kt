package app.privatepdf

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class PrivatePdfApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        PDFBoxResourceLoader.init(this)
    }

    companion object {
        lateinit var instance: PrivatePdfApplication
            private set
    }
}
