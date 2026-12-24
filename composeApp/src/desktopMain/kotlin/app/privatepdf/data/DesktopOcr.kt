package app.privatepdf.data

import java.awt.image.BufferedImage
import java.io.File
import org.bytedeco.tesseract.TessBaseAPI
import org.bytedeco.tesseract.global.tesseract.PSM_AUTO

internal object DesktopOcr {
    private val extractionLock = Any()

    fun recognize(image: BufferedImage, dpi: Int = 144): String {
        val grayscale = BufferedImage(image.width, image.height, BufferedImage.TYPE_BYTE_GRAY)
        try {
            val graphics = grayscale.createGraphics()
            graphics.drawImage(image, 0, 0, null)
            graphics.dispose()
            val samples = grayscale.raster.getPixels(
                0,
                0,
                grayscale.width,
                grayscale.height,
                null as IntArray?,
            )
            val bytes = ByteArray(samples.size) { index -> samples[index].toByte() }
            TessBaseAPI().use { tesseract ->
                check(tesseract.Init(trainedDataDirectory().absolutePath, "eng") == 0) {
                    "Unable to initialize on-device OCR"
                }
                tesseract.SetPageSegMode(PSM_AUTO)
                tesseract.SetImage(bytes, grayscale.width, grayscale.height, 1, grayscale.width)
                tesseract.SetSourceResolution(dpi)
                val text = tesseract.GetUTF8Text()
                    ?: throw IllegalStateException("OCR did not return a result")
                return text.use { it.string.orEmpty().trim() }
            }
        } finally {
            grayscale.flush()
        }
    }

    private fun trainedDataDirectory(): File = synchronized(extractionLock) {
        val directory = File(platformAppPaths().cacheDirectory.toString(), "tessdata")
        check(directory.mkdirs() || directory.isDirectory) { "Unable to create OCR cache" }
        val trainedData = File(directory, "eng.traineddata")
        if (!trainedData.isFile || trainedData.length() == 0L) {
            val temporary = File(directory, "eng.traineddata.tmp")
            val resource = DesktopOcr::class.java.getResourceAsStream("/tessdata/eng.traineddata")
                ?: throw IllegalStateException("Bundled OCR language data is missing")
            resource.use { input ->
                temporary.outputStream().use { output -> input.copyTo(output) }
            }
            if (trainedData.exists()) trainedData.delete()
            check(temporary.renameTo(trainedData)) { "Unable to prepare OCR language data" }
        }
        directory
    }
}
