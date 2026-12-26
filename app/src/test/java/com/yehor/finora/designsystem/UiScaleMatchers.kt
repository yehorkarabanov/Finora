package com.yehor.finora.designsystem

// Matchers of DesignSystemBoundaryTest for raw sizes, text, alpha, radii and hand-made pages and cards. Each returns "<line number>: <line>".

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

private const val PAGE_COLOR = """(?:MaterialTheme\.colorScheme|scheme|colors)\.background\b"""
private val PageBackground = Regex("""\bbackground\(\s*(?:color\s*=\s*)?$PAGE_COLOR""")
private val PageSurface = Regex("""\bcolor\s*=\s*$PAGE_COLOR""")
private val SurfaceShape = Regex("""\bshape\s*=\s*([\w.]+)""")
private val HairlineBorder = Regex("""\.border\(\s*hairline\(\)\s*,\s*(?:shape\s*=\s*)?([\w.]+)""")
private val ControlShapes = setOf("PillShape", "CircleShape")

/** A page drawn by hand: the page colour as a background or on a `Surface`. */
internal fun handmadePages(source: String): List<String> {
    val code = codeText(source)
    return found(code, PageBackground.findAll(code).map { it.range.first } + surfaces(code).filter { PageSurface.containsMatchIn(it.second) }.map { it.first })
}

/**
 * A card drawn by hand: a `Surface` or a hairline border with a shape that is not a control's. `FinoraShape.lg` with a
 * hairline is an inner tile or a keypad cell.
 */
internal fun handmadeCards(source: String): List<String> {
    val code = codeText(source)
    val surfaces = surfaces(code).filter { (_, arguments) -> SurfaceShape.find(arguments)?.let { it.groupValues[1] !in ControlShapes } == true }
    val borders = HairlineBorder.findAll(code).filter { it.groupValues[1] !in ControlShapes + "FinoraShape.lg" }
    return found(code, surfaces.map { it.first } + borders.map { it.range.first })
}

/** [source] without comments and imports; line numbers stay. */
private fun codeText(source: String): String {
    val lines = Array(source.lines().size) { "" }
    codeLines(source).forEach { (i, code) -> lines[i] = code }
    return lines.joinToString("\n")
}

/** Where each `Surface(` stands in [code], with its arguments, which may span lines. */
private fun surfaces(code: String): Sequence<Pair<Int, String>> = Regex("""\bSurface\(""").findAll(code).map { call ->
    var depth = 1
    var end = call.range.last + 1
    while (end < code.length && depth > 0) {
        if (code[end] == '(') depth++ else if (code[end] == ')') depth--
        end++
    }
    call.range.first to code.substring(call.range.last + 1, end)
}

private fun found(code: String, at: Sequence<Int>): List<String> = at.sorted().map { start ->
    val line = code.substring(0, start).count { it == '\n' }
    "${line + 1}: ${code.lines()[line].trim()}"
}.toList()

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
