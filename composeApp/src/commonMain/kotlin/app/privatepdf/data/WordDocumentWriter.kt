package app.privatepdf.data

import app.privatepdf.data.model.PageText
import okio.Buffer

fun createWordDocument(pages: List<PageText>): ByteArray {
    val orderedPages = pages.sortedBy { it.pageIndex }
    val body = orderedPages.mapIndexed { index, page ->
        val paragraphs = page.text.lines().joinToString("") { line ->
            "<w:p><w:r><w:t xml:space=\"preserve\">${xmlEscape(line)}</w:t></w:r></w:p>"
        }
        val pageBreak = if (index < orderedPages.lastIndex) {
            "<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>"
        } else {
            ""
        }
        paragraphs + pageBreak
    }.joinToString("")
    val files = listOf(
        ZipTextFile(
            "[Content_Types].xml",
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>""",
        ),
        ZipTextFile(
            "_rels/.rels",
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>""",
        ),
        ZipTextFile(
            "word/document.xml",
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$body<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/></w:sectPr></w:body></w:document>""",
        ),
    )
    return writeStoredZip(files)
}

private data class ZipTextFile(
    val name: String,
    val content: String,
)

private data class PreparedZipFile(
    val name: ByteArray,
    val content: ByteArray,
    val crc: Int,
    val offset: Int,
)

private fun writeStoredZip(files: List<ZipTextFile>): ByteArray {
    val output = Buffer()
    val prepared = files.map { file ->
        val name = file.name.encodeToByteArray()
        val content = file.content.encodeToByteArray()
        val prepared = PreparedZipFile(name, content, crc32(content), output.size.toInt())
        output.intLe(0x04034B50)
        output.shortLe(20)
        output.shortLe(0)
        output.shortLe(0)
        output.shortLe(0)
        output.shortLe(0)
        output.intLe(prepared.crc.toLong())
        output.intLe(content.size.toLong())
        output.intLe(content.size.toLong())
        output.shortLe(name.size)
        output.shortLe(0)
        output.write(name)
        output.write(content)
        prepared
    }
    val centralOffset = output.size.toInt()
    prepared.forEach { file ->
        output.intLe(0x02014B50)
        output.shortLe(20)
        output.shortLe(20)
        output.shortLe(0)
        output.shortLe(0)
        output.shortLe(0)
        output.shortLe(0)
        output.intLe(file.crc.toLong())
        output.intLe(file.content.size.toLong())
        output.intLe(file.content.size.toLong())
        output.shortLe(file.name.size)
        output.shortLe(0)
        output.shortLe(0)
        output.shortLe(0)
        output.shortLe(0)
        output.intLe(0)
        output.intLe(file.offset.toLong())
        output.write(file.name)
    }
    val centralSize = output.size.toInt() - centralOffset
    output.intLe(0x06054B50)
    output.shortLe(0)
    output.shortLe(0)
    output.shortLe(prepared.size)
    output.shortLe(prepared.size)
    output.intLe(centralSize.toLong())
    output.intLe(centralOffset.toLong())
    output.shortLe(0)
    return output.readByteArray()
}

private fun Buffer.shortLe(value: Int) {
    writeShortLe(value)
}

private fun Buffer.intLe(value: Long) {
    writeIntLe(value.toInt())
}

private fun crc32(bytes: ByteArray): Int {
    var crc = 0xFFFFFFFF.toInt()
    bytes.forEach { byte ->
        crc = crc xor (byte.toInt() and 0xFF)
        repeat(8) {
            crc = (crc ushr 1) xor (0xEDB88320.toInt() and -(crc and 1))
        }
    }
    return crc.inv()
}

private fun xmlEscape(value: String): String = buildString {
    value.forEach { character ->
        when (character) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            else -> append(character)
        }
    }
}
