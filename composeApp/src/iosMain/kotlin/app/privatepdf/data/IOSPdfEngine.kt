@file:OptIn(
    kotlinx.cinterop.ExperimentalForeignApi::class,
    kotlinx.cinterop.BetaInteropApi::class,
)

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
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import platform.CoreGraphics.CGSizeMake
import platform.CoreGraphics.CGRectMake
import platform.CoreImage.CIContext
import platform.CoreImage.CIFilter
import platform.CoreImage.CIImage
import platform.CoreImage.autoAdjustmentFilters
import platform.CoreImage.createCGImage
import platform.CoreImage.filterWithName
import platform.CoreImage.kCIInputContrastKey
import platform.CoreImage.kCIInputImageKey
import platform.CoreImage.kCIInputSaturationKey
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSUUID
import platform.Foundation.dataWithBytes
import platform.Foundation.getBytes
import platform.Foundation.setValue
import platform.PDFKit.PDFAnnotation
import platform.PDFKit.PDFAnnotationKeyWidgetDefaultValue
import platform.PDFKit.PDFAnnotationKeyWidgetFieldType
import platform.PDFKit.PDFAnnotationKeyWidgetValue
import platform.PDFKit.PDFAllowsCommenting
import platform.PDFKit.PDFAllowsContentCopying
import platform.PDFKit.PDFAllowsDocumentAssembly
import platform.PDFKit.PDFAllowsDocumentChanges
import platform.PDFKit.PDFAllowsFormFieldEntry
import platform.PDFKit.PDFAllowsHighQualityPrinting
import platform.PDFKit.PDFAllowsLowQualityPrinting
import platform.PDFKit.PDFDocument
import platform.PDFKit.PDFDocumentAccessPermissionsOption
import platform.PDFKit.PDFDocumentOwnerPasswordOption
import platform.PDFKit.PDFDocumentUserPasswordOption
import platform.PDFKit.PDFPage
import platform.PDFKit.fieldName
import platform.PDFKit.kPDFDisplayBoxMediaBox
import platform.UIKit.UIColor
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePNGRepresentation
import platform.UIKit.UIBezierPath
import platform.UIKit.UIRectFill
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNRecognizeTextRequest
import platform.Vision.VNRecognizedText
import platform.Vision.VNRecognizedTextObservation
import platform.Vision.VNRequestTextRecognitionLevelAccurate

class IOSPdfEngine : PdfEngine {
    override suspend fun inspect(input: ByteArray, password: String?): PdfInfo {
        val document = load(input, password)
        return PdfInfo(
            pageCount = document.pageCount.toInt(),
            title = document.documentAttributes?.get("Title") as? String,
            isProtected = document.isEncrypted,
        )
    }

    override suspend fun merge(inputs: List<ByteArray>): ByteArray {
        require(inputs.size >= 2) { "At least two PDFs are required" }
        val target = PDFDocument()
        inputs.forEach { input ->
            val source = load(input)
            source.pageIndices().forEach { index ->
                target.insertPage(source.page(index), atIndex = target.pageCount.toULong())
            }
        }
        return save(target)
    }

    override suspend fun split(input: ByteArray, pageRanges: List<IntRange>): List<ByteArray> {
        val source = load(input)
        return pageRanges.map { range ->
            require(range.first >= 0 && range.last >= range.first && range.last < source.pageCount.toInt()) {
                "Invalid page range"
            }
            val target = PDFDocument()
            range.forEach { index ->
                target.insertPage(source.page(index), atIndex = target.pageCount.toULong())
            }
            save(target)
        }
    }

    override suspend fun organize(
        input: ByteArray,
        pageOrder: List<Int>,
        rotations: Map<Int, Int>,
    ): ByteArray {
        val source = load(input)
        require(pageOrder.isNotEmpty() && pageOrder.distinct().size == pageOrder.size) {
            "Page order must contain unique source pages"
        }
        val target = PDFDocument()
        pageOrder.forEach { pageIndex ->
            require(pageIndex in 0 until source.pageCount.toInt()) { "Invalid page index" }
            val page = source.page(pageIndex)
            val delta = rotations[pageIndex] ?: 0
            require(delta % 90 == 0) { "Rotation must be a multiple of 90 degrees" }
            page.rotation = ((page.rotation + delta.toLong()) % 360 + 360) % 360
            target.insertPage(page, atIndex = target.pageCount.toULong())
        }
        return save(target)
    }

    override suspend fun compress(input: ByteArray, quality: CompressQuality): ByteArray {
        val dpi = when (quality) {
            CompressQuality.LOW -> 96.0
            CompressQuality.MEDIUM -> 144.0
            CompressQuality.HIGH -> 192.0
        }
        val maximumDimension = when (quality) {
            CompressQuality.LOW -> 1280.0
            CompressQuality.MEDIUM -> 1800.0
            CompressQuality.HIGH -> 2400.0
        }
        val jpegQuality = when (quality) {
            CompressQuality.LOW -> 0.45
            CompressQuality.MEDIUM -> 0.65
            CompressQuality.HIGH -> 0.82
        }
        val source = load(input)
        val target = PDFDocument()
        source.pageIndices().forEach { index ->
            val page = source.page(index)
            val rendered = renderImage(page, dpi)
            val scaled = scaleToFit(rendered, maximumDimension)
            val image = UIImageJPEGRepresentation(scaled, jpegQuality)
                ?.let { UIImage(data = it) }
                ?: scaled
            addImagePage(target, page, image)
        }
        return save(target)
    }

    override suspend fun protect(input: ByteArray, options: ProtectionOptions): ByteArray {
        require(options.userPassword.isNotEmpty()) { "A user password is required" }
        require(options.ownerPassword.isNotEmpty()) { "An owner password is required" }
        val document = load(input)
        var permissions = 0uL
        if (options.allowPrinting) {
            permissions = permissions or PDFAllowsLowQualityPrinting or PDFAllowsHighQualityPrinting
        }
        if (options.allowEditing) {
            permissions = permissions or PDFAllowsDocumentChanges or PDFAllowsDocumentAssembly or
                PDFAllowsCommenting or PDFAllowsFormFieldEntry
        }
        if (options.allowCopying) permissions = permissions or PDFAllowsContentCopying
        val writeOptions = mapOf<Any?, Any?>(
            PDFDocumentOwnerPasswordOption to options.ownerPassword,
            PDFDocumentUserPasswordOption to options.userPassword,
            PDFDocumentAccessPermissionsOption to permissions,
        )
        val data = document.dataRepresentationWithOptions(writeOptions)
            ?: throw IllegalStateException("PDFKit could not encrypt this document")
        return data.toByteArray()
    }

    override suspend fun redact(
        input: ByteArray,
        redactions: List<RedactionBox>,
        password: String?,
    ): ByteArray {
        require(redactions.isNotEmpty()) { "At least one redaction is required" }
        val source = load(input, password)
        val target = PDFDocument()
        source.pageIndices().forEach { index ->
            val page = source.page(index)
            val boxes = redactions.filter { it.pageIndex == index }
            if (boxes.isEmpty()) {
                target.insertPage(page, atIndex = target.pageCount.toULong())
            } else {
                val image = renderImage(page, 144.0)
                val width = image.size.useContents { width }
                val height = image.size.useContents { height }
                val redacted = UIGraphicsImageRenderer(image.size).imageWithActions {
                    image.drawInRect(CGRectMake(0.0, 0.0, width, height))
                    UIColor.blackColor.setFill()
                    boxes.forEach { box ->
                        UIRectFill(
                            CGRectMake(
                                box.x.toDouble() * width,
                                box.y.toDouble() * height,
                                box.width.toDouble() * width,
                                box.height.toDouble() * height,
                            ),
                        )
                    }
                }
                addImagePage(target, page, redacted)
            }
        }
        return save(target)
    }

    override suspend fun sign(
        input: ByteArray,
        signatures: List<SignatureMark>,
        formValues: Map<String, String>,
        password: String?,
    ): ByteArray {
        val document = load(input, password)
        document.pageIndices().forEach { index ->
            document.page(index).annotations.forEach { item ->
                val annotation = item as? PDFAnnotation ?: return@forEach
                val name = annotation.fieldName ?: return@forEach
                val value = formValues[name] ?: return@forEach
                annotation.setValue(value, forAnnotationKey = PDFAnnotationKeyWidgetValue)
                annotation.setValue(value, forAnnotationKey = PDFAnnotationKeyWidgetDefaultValue)
            }
        }
        signatures.groupBy { it.pageIndex }.forEach { (pageIndex, marks) ->
            require(pageIndex in 0 until document.pageCount.toInt()) { "Invalid signature page" }
            val page = document.page(pageIndex)
            val image = renderImage(page, 144.0)
            val width = image.size.useContents { width }
            val height = image.size.useContents { height }
            val signed = UIGraphicsImageRenderer(image.size).imageWithActions {
                image.drawInRect(CGRectMake(0.0, 0.0, width, height))
                UIColor.colorWithRed(20 / 255.0, green = 45 / 255.0, blue = 110 / 255.0, alpha = 1.0).setStroke()
                marks.forEach { mark ->
                    mark.strokes.forEach { stroke ->
                        val path = UIBezierPath()
                        path.lineWidth = 2.0
                        val first = stroke.first()
                        path.moveToPoint(
                            platform.CoreGraphics.CGPointMake(
                                first.x.toDouble() * width,
                                first.y.toDouble() * height,
                            ),
                        )
                        stroke.drop(1).forEach { point ->
                            path.addLineToPoint(
                                platform.CoreGraphics.CGPointMake(
                                    point.x.toDouble() * width,
                                    point.y.toDouble() * height,
                                ),
                            )
                        }
                        path.stroke()
                    }
                }
            }
            val replacement = PDFPage(image = signed)
                ?: throw IllegalStateException("Unable to create signed page")
            replacement.setBounds(page.boundsForBox(kPDFDisplayBoxMediaBox), forBox = kPDFDisplayBoxMediaBox)
            document.removePageAtIndex(pageIndex.toULong())
            document.insertPage(replacement, atIndex = pageIndex.toULong())
        }
        return save(document)
    }

    override suspend fun convert(
        input: ByteArray,
        format: ConversionFormat,
        password: String?,
    ): List<ConvertedFile> {
        if (format == ConversionFormat.WORD) {
            return listOf(
                ConvertedFile(
                    "document.docx",
                    createWordDocument(extractText(input, password)),
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                ),
            )
        }
        val document = load(input, password)
        val extension = if (format == ConversionFormat.PNG) "png" else "jpg"
        val mimeType = if (format == ConversionFormat.PNG) "image/png" else "image/jpeg"
        return document.pageIndices().map { index ->
            val image = renderImage(document.page(index), 144.0)
            val data = if (format == ConversionFormat.PNG) {
                UIImagePNGRepresentation(image)
            } else {
                UIImageJPEGRepresentation(image, 0.9)
            } ?: throw IllegalStateException("Unable to encode page image")
            ConvertedFile("page-${index + 1}.$extension", data.toByteArray(), mimeType)
        }
    }

    override suspend fun imagesToPdf(images: List<ImageInput>): ByteArray {
        require(images.isNotEmpty()) { "At least one image is required" }
        val document = PDFDocument()
        images.forEach { input ->
            val data = input.bytes.toNSData()
            val original = UIImage(data = data) ?: throw IllegalArgumentException("Unsupported image: ${input.name}")
            val image = applyScanFilter(original, input.filter)
            val page = PDFPage(image = image) ?: throw IllegalStateException("Unable to create PDF page")
            val width = image.size.useContents { width }
            val height = image.size.useContents { height }
            val bounds = if (width > height) {
                CGRectMake(0.0, 0.0, 842.0, 595.0)
            } else {
                CGRectMake(0.0, 0.0, 595.0, 842.0)
            }
            page.setBounds(bounds, forBox = kPDFDisplayBoxMediaBox)
            document.insertPage(page, atIndex = document.pageCount.toULong())
        }
        return save(document)
    }

    override suspend fun extractText(input: ByteArray, password: String?): List<PageText> {
        val document = load(input, password)
        val pages = mutableListOf<PageText>()
        document.pageIndices().forEach { index ->
            val page = document.page(index)
            val embedded = page.string?.trim().orEmpty()
            val text = if (embedded.isBlank()) recognizePage(page) else embedded
            pages += PageText(index, text)
        }
        return pages
    }

    override suspend fun formFields(input: ByteArray, password: String?): List<FormField> {
        val document = load(input, password)
        val fields = linkedMapOf<String, FormField>()
        document.pageIndices().forEach { index ->
            document.page(index).annotations.forEach annotations@{ item ->
                val annotation = item as? PDFAnnotation ?: return@annotations
                val name = annotation.fieldName ?: return@annotations
                val type = (annotation.valueForAnnotationKey(PDFAnnotationKeyWidgetFieldType) as? String)
                    ?.removePrefix("/")
                    .orEmpty()
                val value = annotation.valueForAnnotationKey(PDFAnnotationKeyWidgetValue) as? String
                if (!fields.containsKey(name)) {
                    fields[name] = FormField(name, type, value.orEmpty())
                }
            }
        }
        return fields.values.toList()
    }

    override suspend fun renderPage(
        input: ByteArray,
        pageIndex: Int,
        password: String?,
        dpi: Float,
    ): ByteArray {
        val document = load(input, password)
        require(pageIndex in 0 until document.pageCount.toInt()) { "Invalid page index" }
        val image = renderImage(document.page(pageIndex), dpi.toDouble())
        return UIImagePNGRepresentation(image)?.toByteArray()
            ?: throw IllegalStateException("Unable to render page")
    }

    private fun load(input: ByteArray, password: String? = null): PDFDocument {
        val document = PDFDocument(data = input.toNSData())
            ?: throw IllegalArgumentException("Invalid PDF document")
        if (document.isEncrypted && document.isLocked) {
            check(document.unlockWithPassword(password.orEmpty())) { "Invalid PDF password" }
        }
        return document
    }

    private fun save(document: PDFDocument): ByteArray = document.dataRepresentation()?.toByteArray()
        ?: throw IllegalStateException("Unable to serialize PDF")

    private fun PDFDocument.pageIndices(): IntRange = 0 until pageCount.toInt()

    private fun PDFDocument.page(index: Int): PDFPage = requireNotNull(pageAtIndex(index.toULong())) {
        "Missing PDF page $index"
    }

    private fun addImagePage(target: PDFDocument, sourcePage: PDFPage, image: UIImage) {
        val page = PDFPage(image = image) ?: throw IllegalStateException("Unable to create image page")
        page.setBounds(sourcePage.boundsForBox(kPDFDisplayBoxMediaBox), forBox = kPDFDisplayBoxMediaBox)
        target.insertPage(page, atIndex = target.pageCount.toULong())
    }

    private fun renderImage(page: PDFPage, dpi: Double): UIImage {
        val bounds = page.boundsForBox(kPDFDisplayBoxMediaBox)
        val scale = dpi / 72.0
        val width = bounds.useContents { size.width }
        val height = bounds.useContents { size.height }
        return page.thumbnailOfSize(
            CGSizeMake(width * scale, height * scale),
            forBox = kPDFDisplayBoxMediaBox,
        )
    }

    private fun scaleToFit(image: UIImage, maximumDimension: Double): UIImage {
        val width = image.size.useContents { width }
        val height = image.size.useContents { height }
        val largest = maxOf(width, height)
        if (largest <= maximumDimension) return image
        val scale = maximumDimension / largest
        val size = CGSizeMake(width * scale, height * scale)
        return UIGraphicsImageRenderer(size).imageWithActions {
            image.drawInRect(CGRectMake(0.0, 0.0, size.useContents { width }, size.useContents { height }))
        }
    }

    private fun applyScanFilter(image: UIImage, filter: ScanFilter): UIImage {
        if (filter == ScanFilter.COLOR) return image
        val cgImage = image.CGImage ?: return image
        val input = CIImage(cGImage = cgImage)
        val context = CIContext()
        var output = input
        when (filter) {
            ScanFilter.AUTO -> {
                input.autoAdjustmentFilters().forEach { item ->
                    val adjustment = item as? CIFilter ?: return@forEach
                    adjustment.setValue(output, forKey = kCIInputImageKey)
                    output = adjustment.outputImage ?: output
                }
            }
            ScanFilter.GRAYSCALE, ScanFilter.BLACK_AND_WHITE -> {
                val controls = CIFilter.filterWithName("CIColorControls")
                    ?: throw IllegalStateException("Color controls filter is unavailable")
                controls.setValue(output, forKey = kCIInputImageKey)
                controls.setValue(0.0, forKey = kCIInputSaturationKey)
                if (filter == ScanFilter.BLACK_AND_WHITE) {
                    controls.setValue(4.0, forKey = kCIInputContrastKey)
                }
                output = controls.outputImage ?: output
            }
            ScanFilter.COLOR -> Unit
        }
        val filtered = context.createCGImage(output, fromRect = output.extent) ?: return image
        return UIImage(cGImage = filtered, scale = image.scale, orientation = image.imageOrientation)
    }

    private suspend fun recognizePage(page: PDFPage): String {
        val image = renderImage(page, 144.0)
        val cgImage = image.CGImage ?: return ""
        return kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
            val request = VNRecognizeTextRequest { request, error ->
                if (!continuation.isActive) return@VNRecognizeTextRequest
                if (error != null) {
                    continuation.resumeWithException(IllegalStateException(error.localizedDescription))
                    return@VNRecognizeTextRequest
                }
                val observations = request?.results.orEmpty().filterIsInstance<VNRecognizedTextObservation>()
                val text = observations.joinToString("\n") { observation ->
                    val candidate = observation.topCandidates(1u).firstOrNull() as? VNRecognizedText
                    candidate?.string.orEmpty()
                }
                continuation.resume(text)
            }
            request.recognitionLevel = VNRequestTextRecognitionLevelAccurate
            val handler = VNImageRequestHandler(cGImage = cgImage, options = emptyMap<Any?, Any?>())
            try {
                memScoped {
                    val error = alloc<ObjCObjectVar<NSError?>>()
                    val success = handler.performRequests(listOf(request), error.ptr)
                    if (!success && continuation.isActive) {
                        continuation.resumeWithException(
                            IllegalStateException(error.value?.localizedDescription ?: "Text recognition failed"),
                        )
                    }
                }
            } catch (throwable: Throwable) {
                if (continuation.isActive) continuation.resumeWithException(throwable)
            }
        }
    }
}

private fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { pinned ->
        NSData.dataWithBytes(pinned.addressOf(0), size.toULong())
    }
}

private fun NSData.toByteArray(): ByteArray {
    val output = ByteArray(length.toInt())
    if (output.isNotEmpty()) {
        val data = this
        output.usePinned { pinned ->
            data.getBytes(pinned.addressOf(0), output.size.toULong())
        }
    }
    return output
}

actual fun createPdfEngine(): PdfEngine = IOSPdfEngine()

actual fun createDocumentId(): String = NSUUID().UUIDString
