package app.privatepdf.data

import app.privatepdf.data.model.CompressQuality
import app.privatepdf.data.model.ConversionFormat
import app.privatepdf.data.model.ConvertedFile
import app.privatepdf.data.model.FormField
import app.privatepdf.data.model.ImageInput
import app.privatepdf.data.model.PageText
import app.privatepdf.data.model.PdfInfo
import app.privatepdf.data.model.ProtectionOptions
import app.privatepdf.data.model.RedactionBox
import app.privatepdf.data.model.ScanFilter
import app.privatepdf.data.model.SignatureMark
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.rendering.ImageType
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper

class AndroidPdfEngine : PdfEngine {
    override suspend fun inspect(input: ByteArray, password: String?): PdfInfo {
        return try {
            load(input, password).use { document ->
                PdfInfo(
                    pageCount = document.numberOfPages,
                    title = document.documentInformation?.title,
                    isProtected = document.isEncrypted,
                )
            }
        } catch (_: InvalidPasswordException) {
            PdfInfo(pageCount = 0, isProtected = true)
        }
    }

    override suspend fun merge(inputs: List<ByteArray>): ByteArray {
        require(inputs.size >= 2) { "At least two PDFs are required" }
        val merger = PDFMergerUtility()
        inputs.forEach { merger.addSource(ByteArrayInputStream(it)) }
        val output = ByteArrayOutputStream()
        merger.destinationStream = output
        merger.mergeDocuments(MemoryUsageSetting.setupMainMemoryOnly())
        return output.toByteArray()
    }

    override suspend fun split(input: ByteArray, pageRanges: List<IntRange>): List<ByteArray> {
        load(input).use { source ->
            return pageRanges.map { range ->
                require(range.first >= 0 && range.last >= range.first && range.last < source.numberOfPages) {
                    "Invalid page range"
                }
                PDDocument().use { target ->
                    range.forEach { target.importPage(source.getPage(it)) }
                    save(target)
                }
            }
        }
    }

    override suspend fun organize(
        input: ByteArray,
        pageOrder: List<Int>,
        rotations: Map<Int, Int>,
    ): ByteArray {
        load(input).use { source ->
            require(pageOrder.isNotEmpty() && pageOrder.distinct().size == pageOrder.size) {
                "Page order must contain unique source pages"
            }
            PDDocument().use { target ->
                pageOrder.forEach { pageIndex ->
                    require(pageIndex in source.indices) { "Invalid page index" }
                    val sourcePage = source.getPage(pageIndex)
                    val targetPage = target.importPage(sourcePage)
                    val rotation = (sourcePage.rotation + (rotations[pageIndex] ?: 0)) % 360
                    targetPage.rotation = ((rotation + 360) % 360).also {
                        require(it % 90 == 0) { "Rotation must be a multiple of 90 degrees" }
                    }
                }
                return save(target)
            }
        }
    }

    override suspend fun compress(input: ByteArray, quality: CompressQuality): ByteArray {
        val dpi = when (quality) {
            CompressQuality.LOW -> 96f
            CompressQuality.MEDIUM -> 144f
            CompressQuality.HIGH -> 192f
        }
        val maximumDimension = when (quality) {
            CompressQuality.LOW -> 1280
            CompressQuality.MEDIUM -> 1800
            CompressQuality.HIGH -> 2400
        }
        val jpegQuality = when (quality) {
            CompressQuality.LOW -> 0.45f
            CompressQuality.MEDIUM -> 0.65f
            CompressQuality.HIGH -> 0.82f
        }
        load(input).use { source ->
            PDDocument().use { target ->
                val renderer = PDFRenderer(source)
                source.indices.forEach { pageIndex ->
                    val page = source.getPage(pageIndex)
                    val rendered = renderer.renderImageWithDPI(pageIndex, dpi, ImageType.RGB)
                    val scaled = scaleToFit(rendered, maximumDimension)
                    addImagePage(target, page, scaled, ConversionFormat.JPEG, jpegQuality)
                    rendered.recycle()
                    if (scaled !== rendered) scaled.recycle()
                }
                return save(target)
            }
        }
    }

    override suspend fun protect(input: ByteArray, options: ProtectionOptions): ByteArray {
        require(options.userPassword.isNotEmpty()) { "A user password is required" }
        require(options.ownerPassword.isNotEmpty()) { "An owner password is required" }
        load(input).use { document ->
            val permissions = AccessPermission()
            permissions.setCanPrint(options.allowPrinting)
            permissions.setCanExtractContent(options.allowCopying)
            permissions.setCanModify(options.allowEditing)
            val policy = StandardProtectionPolicy(
                options.ownerPassword,
                options.userPassword,
                permissions,
            )
            policy.encryptionKeyLength = 128
            document.protect(policy)
            return save(document)
        }
    }

    override suspend fun redact(
        input: ByteArray,
        redactions: List<RedactionBox>,
        password: String?,
    ): ByteArray {
        require(redactions.isNotEmpty()) { "At least one redaction is required" }
        load(input, password).use { source ->
            require(redactions.all { it.pageIndex in source.indices }) { "Invalid redaction page" }
            PDDocument().use { target ->
                val renderer = PDFRenderer(source)
                source.indices.forEach { pageIndex ->
                    val pageRedactions = redactions.filter { it.pageIndex == pageIndex }
                    if (pageRedactions.isEmpty()) {
                        target.importPage(source.getPage(pageIndex))
                    } else {
                        val rendered = renderer.renderImageWithDPI(pageIndex, 144f, ImageType.RGB)
                        val image = rendered.copy(Bitmap.Config.ARGB_8888, true)
                        rendered.recycle()
                        val canvas = Canvas(image)
                        val paint = Paint().apply {
                            color = Color.BLACK
                            style = Paint.Style.FILL
                        }
                        pageRedactions.forEach { box ->
                            canvas.drawRect(
                                box.x * image.width,
                                box.y * image.height,
                                (box.x + box.width) * image.width,
                                (box.y + box.height) * image.height,
                                paint,
                            )
                        }
                        addImagePage(target, source.getPage(pageIndex), image, ConversionFormat.JPEG, 0.92f)
                        image.recycle()
                    }
                }
                return save(target)
            }
        }
    }

    override suspend fun sign(
        input: ByteArray,
        signatures: List<SignatureMark>,
        formValues: Map<String, String>,
        password: String?,
    ): ByteArray {
        load(input, password).use { document ->
            val form = document.documentCatalog.acroForm
            formValues.forEach { (name, value) ->
                val field = form?.getField(name)
                requireNotNull(field) { "Form field not found: $name" }
                field.setValue(value)
            }
            signatures.forEach { signature ->
                require(signature.pageIndex in sourceIndices(document)) { "Invalid signature page" }
                val page = document.getPage(signature.pageIndex)
                val box = page.cropBox
                PDPageContentStream(
                    document,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true,
                ).use { content ->
                    content.setStrokingColor(20 / 255f, 45 / 255f, 110 / 255f)
                    content.setLineWidth(2f)
                    signature.strokes.forEach { stroke ->
                        val first = stroke.first()
                        content.moveTo(
                            box.lowerLeftX + first.x * box.width,
                            box.lowerLeftY + (1f - first.y) * box.height,
                        )
                        stroke.drop(1).forEach { point ->
                            content.lineTo(
                                box.lowerLeftX + point.x * box.width,
                                box.lowerLeftY + (1f - point.y) * box.height,
                            )
                        }
                        content.stroke()
                    }
                }
            }
            return save(document)
        }
    }

    override suspend fun convert(
        input: ByteArray,
        format: ConversionFormat,
        password: String?,
    ): List<ConvertedFile> {
        if (format == ConversionFormat.WORD) return listOf(convertToWord(input, password))
        load(input, password).use { document ->
            val renderer = PDFRenderer(document)
            val extension = if (format == ConversionFormat.PNG) "png" else "jpg"
            val mimeType = if (format == ConversionFormat.PNG) "image/png" else "image/jpeg"
            return document.indices.map { pageIndex ->
                val image = renderer.renderImageWithDPI(pageIndex, 144f, ImageType.RGB)
                val bytes = encodeImage(image, format, 0.9f)
                image.recycle()
                ConvertedFile("page-${pageIndex + 1}.$extension", bytes, mimeType)
            }
        }
    }

    override suspend fun imagesToPdf(images: List<ImageInput>): ByteArray {
        require(images.isNotEmpty()) { "At least one image is required" }
        PDDocument().use { document ->
            images.forEach { input ->
                val image = BitmapFactory.decodeByteArray(input.bytes, 0, input.bytes.size)
                    ?: throw IllegalArgumentException("Unsupported image: ${input.name}")
                val pageSize = if (image.width > image.height) {
                    PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width)
                } else {
                    PDRectangle.A4
                }
                val page = PDPage(pageSize)
                document.addPage(page)
                val filtered = applyScanFilter(image, input.filter)
                val filteredBytes = encodeImage(filtered, ConversionFormat.JPEG, 0.92f)
                val imageObject = PDImageXObject.createFromByteArray(document, filteredBytes, input.name)
                val scale = minOf(pageSize.width / image.width, pageSize.height / image.height)
                val width = image.width * scale
                val height = image.height * scale
                PDPageContentStream(document, page).use { content ->
                    content.drawImage(
                        imageObject,
                        (pageSize.width - width) / 2f,
                        (pageSize.height - height) / 2f,
                        width,
                        height,
                    )
                }
                image.recycle()
                if (filtered !== image) filtered.recycle()
            }
            return save(document)
        }
    }

    override suspend fun extractText(input: ByteArray, password: String?): List<PageText> {
        load(input, password).use { document ->
            val stripper = PDFTextStripper()
            stripper.sortByPosition = true
            return document.indices.map { pageIndex ->
                stripper.startPage = pageIndex + 1
                stripper.endPage = pageIndex + 1
                val embedded = stripper.getText(document).trim()
                val text = if (embedded.isBlank()) recognizePage(document, pageIndex) else embedded
                PageText(pageIndex, text)
            }
        }
    }

    override suspend fun formFields(input: ByteArray, password: String?): List<FormField> {
        load(input, password).use { document ->
            return document.documentCatalog.acroForm?.fields.orEmpty().map { field ->
                FormField(
                    name = field.fullyQualifiedName,
                    type = field.fieldType,
                    value = runCatching { field.valueAsString.orEmpty() }.getOrDefault(""),
                )
            }
        }
    }

    override suspend fun renderPage(
        input: ByteArray,
        pageIndex: Int,
        password: String?,
        dpi: Float,
    ): ByteArray {
        load(input, password).use { document ->
            require(pageIndex in document.indices) { "Invalid page index" }
            val image = PDFRenderer(document).renderImageWithDPI(pageIndex, dpi, ImageType.RGB)
            val bytes = encodeImage(image, ConversionFormat.PNG, 1f)
            image.recycle()
            return bytes
        }
    }

    private fun load(input: ByteArray, password: String? = null): PDDocument =
        PDDocument.load(ByteArrayInputStream(input), password ?: "")

    private fun save(document: PDDocument): ByteArray {
        val output = ByteArrayOutputStream()
        document.save(output)
        return output.toByteArray()
    }

    private fun sourceIndices(document: PDDocument): IntRange = 0 until document.numberOfPages

    private val PDDocument.indices: IntRange
        get() = 0 until numberOfPages

    private fun addImagePage(
        target: PDDocument,
        sourcePage: PDPage,
        image: Bitmap,
        format: ConversionFormat,
        quality: Float,
    ) {
        val pageSize = PDRectangle(sourcePage.cropBox.width, sourcePage.cropBox.height)
        val page = PDPage(pageSize)
        target.addPage(page)
        val bytes = encodeImage(image, format, quality)
        val imageObject = PDImageXObject.createFromByteArray(target, bytes, "page")
        PDPageContentStream(target, page).use { content ->
            content.drawImage(imageObject, 0f, 0f, pageSize.width, pageSize.height)
        }
    }

    private fun applyScanFilter(image: Bitmap, filter: ScanFilter): Bitmap {
        val effectiveFilter = if (filter == ScanFilter.AUTO && isMostlyMonochrome(image)) {
            ScanFilter.GRAYSCALE
        } else if (filter == ScanFilter.AUTO) {
            ScanFilter.COLOR
        } else {
            filter
        }
        if (effectiveFilter == ScanFilter.COLOR) return image
        val grayscale = createGrayscale(image)
        if (effectiveFilter == ScanFilter.GRAYSCALE) return grayscale
        val pixels = IntArray(image.width * image.height)
        grayscale.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        val threshold = pixels.averageOf { Color.red(it) }.toInt()
        val output = IntArray(pixels.size) { index ->
            if (Color.red(pixels[index]) >= threshold) Color.WHITE else Color.BLACK
        }
        grayscale.recycle()
        return Bitmap.createBitmap(
            output,
            0,
            image.width,
            image.width,
            image.height,
            Bitmap.Config.ARGB_8888,
        )
    }

    private fun createGrayscale(image: Bitmap): Bitmap {
        val grayscale = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        Canvas(grayscale).drawBitmap(image, 0f, 0f, paint)
        return grayscale
    }

    private fun isMostlyMonochrome(image: Bitmap): Boolean {
        var saturationTotal = 0.0
        var samples = 0
        val stepX = (image.width / 20).coerceAtLeast(1)
        val stepY = (image.height / 20).coerceAtLeast(1)
        for (y in 0 until image.height step stepY) {
            for (x in 0 until image.width step stepX) {
                val color = image.getPixel(x, y)
                val maximum = maxOf(Color.red(color), Color.green(color), Color.blue(color))
                val minimum = minOf(Color.red(color), Color.green(color), Color.blue(color))
                saturationTotal += if (maximum == 0) 0.0 else (maximum - minimum).toDouble() / maximum
                samples++
            }
        }
        return samples > 0 && saturationTotal / samples < 0.12
    }

    private fun scaleToFit(image: Bitmap, maximumDimension: Int): Bitmap {
        val largest = maxOf(image.width, image.height)
        if (largest <= maximumDimension) return image
        val scale = maximumDimension.toDouble() / largest
        val width = (image.width * scale).toInt().coerceAtLeast(1)
        val height = (image.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(image, width, height, true)
    }

    private fun encodeImage(image: Bitmap, format: ConversionFormat, quality: Float): ByteArray {
        val output = ByteArrayOutputStream()
        val compressFormat = if (format == ConversionFormat.PNG) {
            Bitmap.CompressFormat.PNG
        } else {
            Bitmap.CompressFormat.JPEG
        }
        check(image.compress(compressFormat, (quality * 100).toInt(), output)) {
            "Unable to encode image"
        }
        return output.toByteArray()
    }

    private suspend fun recognizePage(document: PDDocument, pageIndex: Int): String {
        val image = PDFRenderer(document).renderImageWithDPI(pageIndex, 144f, ImageType.RGB)
        return try {
            recognizeText(image)
        } finally {
            image.recycle()
        }
    }

    private suspend fun recognizeText(image: Bitmap): String = suspendCancellableCoroutine { continuation ->
        recognizer.process(InputImage.fromBitmap(image, 0))
            .addOnSuccessListener { result ->
                if (continuation.isActive) continuation.resume(result.text)
            }
            .addOnFailureListener { error ->
                if (continuation.isActive) continuation.resumeWithException(error)
            }
    }

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private fun IntArray.averageOf(selector: (Int) -> Int): Double {
        if (isEmpty()) return 127.0
        var total = 0L
        forEach { total += selector(it) }
        return total.toDouble() / size
    }

    private suspend fun convertToWord(input: ByteArray, password: String?): ConvertedFile {
        return ConvertedFile(
            "document.docx",
            createWordDocument(extractText(input, password)),
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        )
    }

}

actual fun createPdfEngine(): PdfEngine = AndroidPdfEngine()

actual fun createDocumentId(): String = UUID.randomUUID().toString()
