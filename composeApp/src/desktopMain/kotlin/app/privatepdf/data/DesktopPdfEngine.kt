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
import java.awt.Color
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import org.apache.pdfbox.io.MemoryUsageSetting
import org.apache.pdfbox.multipdf.PDFMergerUtility
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.encryption.AccessPermission
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper

class DesktopPdfEngine : PdfEngine {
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
                    rendered.flush()
                    if (scaled !== rendered) scaled.flush()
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
                        val image = renderer.renderImageWithDPI(pageIndex, 144f, ImageType.RGB)
                        val graphics = image.createGraphics()
                        graphics.color = Color.BLACK
                        pageRedactions.forEach { box ->
                            graphics.fillRect(
                                (box.x * image.width).toInt(),
                                (box.y * image.height).toInt(),
                                (box.width * image.width).toInt().coerceAtLeast(1),
                                (box.height * image.height).toInt().coerceAtLeast(1),
                            )
                        }
                        graphics.dispose()
                        addImagePage(target, source.getPage(pageIndex), image, ConversionFormat.JPEG, 0.92f)
                        image.flush()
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
                    content.setStrokingColor(Color(20, 45, 110))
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
                image.flush()
                ConvertedFile("page-${pageIndex + 1}.$extension", bytes, mimeType)
            }
        }
    }

    override suspend fun imagesToPdf(images: List<ImageInput>): ByteArray {
        require(images.isNotEmpty()) { "At least one image is required" }
        PDDocument().use { document ->
            images.forEach { input ->
                val image = ImageIO.read(ByteArrayInputStream(input.bytes))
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
                image.flush()
                if (filtered !== image) filtered.flush()
            }
            return save(document)
        }
    }

    override suspend fun extractText(input: ByteArray, password: String?): List<PageText> {
        load(input, password).use { document ->
            val stripper = PDFTextStripper()
            stripper.sortByPosition = true
            val renderer = PDFRenderer(document)
            return document.indices.map { pageIndex ->
                stripper.startPage = pageIndex + 1
                stripper.endPage = pageIndex + 1
                val embedded = stripper.getText(document).trim()
                val text = embedded.ifBlank {
                    val image = renderer.renderImageWithDPI(pageIndex, 144f, ImageType.RGB)
                    try {
                        DesktopOcr.recognize(image)
                    } finally {
                        image.flush()
                    }
                }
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
            image.flush()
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
        image: BufferedImage,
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

    private fun applyScanFilter(image: BufferedImage, filter: ScanFilter): BufferedImage {
        val effectiveFilter = if (filter == ScanFilter.AUTO && isMostlyMonochrome(image)) {
            ScanFilter.GRAYSCALE
        } else if (filter == ScanFilter.AUTO) {
            ScanFilter.COLOR
        } else {
            filter
        }
        if (effectiveFilter == ScanFilter.COLOR) return image
        if (effectiveFilter == ScanFilter.GRAYSCALE) {
            val grayscale = BufferedImage(image.width, image.height, BufferedImage.TYPE_BYTE_GRAY)
            val graphics = grayscale.createGraphics()
            graphics.drawImage(image, 0, 0, null)
            graphics.dispose()
            return grayscale
        }
        val grayscale = BufferedImage(image.width, image.height, BufferedImage.TYPE_BYTE_GRAY)
        val graphics = grayscale.createGraphics()
        graphics.drawImage(image, 0, 0, null)
        graphics.dispose()
        var total = 0L
        val pixels = grayscale.raster.getPixels(0, 0, image.width, image.height, null as IntArray?)
        pixels.forEach { total += it }
        val threshold = if (pixels.isEmpty()) 127 else (total / pixels.size).toInt()
        val output = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                val sample = grayscale.raster.getSample(x, y, 0)
                val value = if (sample >= threshold) 0xFFFFFF else 0x000000
                output.setRGB(x, y, value)
            }
        }
        grayscale.flush()
        return output
    }

    private fun isMostlyMonochrome(image: BufferedImage): Boolean {
        var saturationTotal = 0.0
        var samples = 0
        val stepX = (image.width / 20).coerceAtLeast(1)
        val stepY = (image.height / 20).coerceAtLeast(1)
        for (y in 0 until image.height step stepY) {
            for (x in 0 until image.width step stepX) {
                val color = Color(image.getRGB(x, y))
                val maximum = maxOf(color.red, color.green, color.blue)
                val minimum = minOf(color.red, color.green, color.blue)
                saturationTotal += if (maximum == 0) 0.0 else (maximum - minimum).toDouble() / maximum
                samples++
            }
        }
        return samples > 0 && saturationTotal / samples < 0.12
    }

    private fun scaleToFit(image: BufferedImage, maximumDimension: Int): BufferedImage {
        val largest = maxOf(image.width, image.height)
        if (largest <= maximumDimension) return image
        val scale = maximumDimension.toDouble() / largest
        val width = (image.width * scale).toInt().coerceAtLeast(1)
        val height = (image.height * scale).toInt().coerceAtLeast(1)
        val scaled = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = scaled.createGraphics()
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        graphics.drawImage(image, 0, 0, width, height, null)
        graphics.dispose()
        return scaled
    }

    private fun encodeImage(image: BufferedImage, format: ConversionFormat, quality: Float): ByteArray {
        val output = ByteArrayOutputStream()
        if (format == ConversionFormat.PNG) {
            ImageIO.write(image, "png", output)
            return output.toByteArray()
        }
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        val parameters = writer.defaultWriteParam
        parameters.compressionMode = ImageWriteParam.MODE_EXPLICIT
        parameters.compressionQuality = quality
        ImageIO.createImageOutputStream(output).use { imageOutput ->
            writer.output = imageOutput
            writer.write(null, IIOImage(image, null, null), parameters)
        }
        writer.dispose()
        return output.toByteArray()
    }

    private suspend fun convertToWord(input: ByteArray, password: String?): ConvertedFile {
        return ConvertedFile(
            "document.docx",
            createWordDocument(extractText(input, password)),
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        )
    }

}

actual fun createPdfEngine(): PdfEngine = DesktopPdfEngine()

actual fun createDocumentId(): String = UUID.randomUUID().toString()
