package app.privatepdf.data

fun parsePageRanges(input: String, pageCount: Int): List<IntRange> {
    require(pageCount > 0) { "The document has no readable pages" }
    val cleaned = input.trim()
    require(cleaned.isNotEmpty()) { "Enter at least one page or range" }
    return cleaned.split(',').map { token ->
        val parts = token.trim().split('-', limit = 2).map { it.trim() }
        require(parts.size in 1..2 && parts.all { it.isNotEmpty() }) { "Invalid page range: $token" }
        val first = parts[0].toIntOrNull()
        val last = if (parts.size == 2) parts[1].toIntOrNull() else first
        require(first != null && last != null) { "Pages must be numbers: $token" }
        require(first >= 1 && last >= first && last <= pageCount) {
            "Pages must be within 1-$pageCount"
        }
        (first - 1)..(last - 1)
    }
}

fun parsePageList(input: String, pageCount: Int): List<Int> {
    val ranges = parsePageRanges(input, pageCount)
    return ranges.flatMap { it.toList() }.distinct()
}
