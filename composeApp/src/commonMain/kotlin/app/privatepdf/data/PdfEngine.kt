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
import app.privatepdf.data.model.SignatureMark

interface PdfEngine {
    suspend fun inspect(input: ByteArray, password: String? = null): PdfInfo
    suspend fun merge(inputs: List<ByteArray>): ByteArray
    suspend fun split(input: ByteArray, pageRanges: List<IntRange>): List<ByteArray>
    suspend fun organize(
        input: ByteArray,
        pageOrder: List<Int>,
        rotations: Map<Int, Int> = emptyMap(),
    ): ByteArray
    suspend fun compress(input: ByteArray, quality: CompressQuality): ByteArray
    suspend fun protect(input: ByteArray, options: ProtectionOptions): ByteArray
    suspend fun redact(
        input: ByteArray,
        redactions: List<RedactionBox>,
        password: String? = null,
    ): ByteArray
    suspend fun sign(
        input: ByteArray,
        signatures: List<SignatureMark>,
        formValues: Map<String, String>,
        password: String? = null,
    ): ByteArray
    suspend fun convert(
        input: ByteArray,
        format: ConversionFormat,
        password: String? = null,
    ): List<ConvertedFile>
    suspend fun imagesToPdf(images: List<ImageInput>): ByteArray
    suspend fun extractText(input: ByteArray, password: String? = null): List<PageText>
    suspend fun formFields(input: ByteArray, password: String? = null): List<FormField>
    suspend fun renderPage(
        input: ByteArray,
        pageIndex: Int,
        password: String? = null,
        dpi: Float = 144f,
    ): ByteArray
}

expect fun createPdfEngine(): PdfEngine

expect fun createDocumentId(): String
