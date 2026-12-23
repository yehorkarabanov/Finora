package com.yehor.finora.designsystem

// Matchers of DesignSystemBoundaryTest for raw sizes, text, alpha and radii. Each returns "<line number>: <line>".

private val RawSize = Regex("""(?<![\w.])(\d+(?:\.\d+)?|\.\d+)f?\.(dp|sp)\b""")
private val NamedConstant =
    Regex("""^(?:(?:private|internal|public)\s+)?val\s+[A-Z]\w*(?:\s*:\s*\w+)?\s*=\s*[\d.]+\.(?:dp|sp)$""")
private val TextOverride =
    Regex("""\b(letterSpacing|fontSize|fontFamily|fontFeatureSettings)\s*=(?!=)|\bFontWeight\.(?!SemiBold\b)\w+""")
private val AlphaUse = Regex("""\balpha\s*(\(|=(?!=))""")
private val FloatLiteral = Regex("""(?<![\w.])(\d+(?:\.\d+)?|\.\d+)f\b""")

private fun isComment(line: String): Boolean = line.trim().let { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }

/** Lines of [source] with comments blanked, as (index, code). */
private fun codeLines(source: String): List<IndexedValue<String>> =
    source.lines().withIndex()
        .filterNot { (_, line) -> isComment(line) || line.trimStart().startsWith("import ") }
        .map { (i, line) -> IndexedValue(i, line.replace(Regex("""\s//\s.*$"""), "").trimEnd()) }

private fun violations(source: String, bad: (index: Int, code: String) -> Boolean): List<String> =
    codeLines(source).filter { (i, code) -> bad(i, code) }.map { (i, code) -> "${i + 1}: ${code.trim()}" }

/** `N.dp` / `N.sp` except `0.dp`. A top-level `val Name = N.dp` with a comment directly above it is allowed. */
internal fun rawSizes(source: String): List<String> {
    val lines = source.lines()
    return violations(source) { i, code ->
        val raw = RawSize.findAll(code).any { it.groupValues[1].toFloat() != 0f }
        val named = NamedConstant.matches(code) && i > 0 && isComment(lines[i - 1])
        raw && !named
    }
}

/** Font overrides, and any `FontWeight` except `SemiBold`. */
internal fun textOverrides(source: String): List<String> = violations(source) { _, code -> TextOverride.containsMatchIn(code) }

/** Alpha literals except 0f and 1f, in `alpha(...)` or `alpha = ...`. */
internal fun rawAlphas(source: String): List<String> = violations(source) { _, code ->
    AlphaUse.findAll(code).any { use ->
        FloatLiteral.findAll(argument(code, use.range.last + 1)).any { it.groupValues[1].toFloat() !in setOf(0f, 1f) }
    }
}

/** The text of one argument starting at [start]: up to the comma or bracket that ends it. */
private fun argument(code: String, start: Int): String {
    var depth = 0
    for (i in start until code.length) {
        when (code[i]) {
            '(' -> depth++
            ')' -> if (depth-- == 0) return code.substring(start, i)
            ',' -> if (depth == 0) return code.substring(start, i)
        }
    }
    return code.substring(start)
}

internal fun rawRadii(source: String): List<String> = violations(source) { _, code -> "RoundedCornerShape(" in code }

/** [source] with every top-level preview function (its name contains `Preview`) blanked; line numbers stay. */
internal fun withoutPreviews(source: String): String = withoutFunctions(source, """\w*Preview\w*""")

/** [source] with every top-level function whose name matches [namePattern] blanked; line numbers stay. */
internal fun withoutFunctions(source: String, namePattern: String): String {
    val declaration = Regex("""^(?:(?:private|internal|public)\s+)?fun\s+$namePattern\s*\(""")
    val opensMore = Regex("""[{(,=]$""")
    var inside = false
    return source.lines().joinToString("\n") { line ->
        when {
            !inside && declaration.containsMatchIn(line) -> {
                inside = opensMore.containsMatchIn(line.trimEnd())
                ""
            }
            inside -> {
                // Ends at a closing bracket in column 0, unless it only closes the parameter list.
                if (line.isNotEmpty() && line[0] in "})" && !opensMore.containsMatchIn(line.trimEnd())) inside = false
                ""
            }
            else -> line
        }
    }
}
