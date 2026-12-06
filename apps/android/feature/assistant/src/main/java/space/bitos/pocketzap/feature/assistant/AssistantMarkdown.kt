package space.bitos.pocketzap.feature.assistant

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.bitos.pocketzap.core.ui.PzColors

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class BulletList(val items: List<String>) : MdBlock
    data class OrderedList(val items: List<String>) : MdBlock
    data class CodeBlock(val code: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Table(
        val headers: List<String>,
        val alignments: List<MdAlign>,
        val rows: List<List<String>>,
    ) : MdBlock
    data object Rule : MdBlock
}

private enum class MdAlign { Left, Center, Right }

private val inlineRegex = Regex(
    """(`[^`\n]+`|\*\*[^*\n]+\*\*|__[^_\n]+__|\*[^*\n]+\*|_[^_\n]+_|\[[^\]\n]+\]\(https?://[^\s)]+\))"""
)
private val headingRegex = Regex("""^(#{1,4})\s+(.+)$""")
private val ruleRegex = Regex("""^(-{3,}|\*{3,}|_{3,})$""")
private val bulletRegex = Regex("""^[-*+]\s+(.+)$""")
private val orderedRegex = Regex("""^\d+[.)]\s+(.+)$""")
private val tableDelimiterCellRegex = Regex("""^:?-{3,}:?$""")

@Composable
internal fun AssistantMarkdownText(
    markdown: String,
    streaming: Boolean,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(markdown) { parseMarkdown(markdown) }
    val inlineCodeBg = PzColors.surface2
    val accentColor = PzColors.accent

    SelectionContainer {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            blocks.forEachIndexed { idx, block ->
                val isLast = idx == blocks.lastIndex
                when (block) {
                    is MdBlock.Heading -> {
                        val size = if (block.level <= 2) 16.sp else 14.5.sp
                        Text(
                            text = formatInline(block.text, inlineCodeBg, accentColor),
                            fontSize = size,
                            fontWeight = FontWeight.Bold,
                            lineHeight = (size.value + 5f).sp,
                            color = PzColors.text,
                        )
                    }
                    is MdBlock.Paragraph -> {
                        Text(
                            text = formatInline(block.text, inlineCodeBg, accentColor),
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = PzColors.text,
                        )
                    }
                    is MdBlock.BulletList -> {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            block.items.forEach { item ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("•", fontSize = 14.sp, color = PzColors.accent, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = formatInline(item, inlineCodeBg, accentColor),
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        color = PzColors.text,
                                    )
                                }
                            }
                        }
                    }
                    is MdBlock.OrderedList -> {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            block.items.forEachIndexed { num, item ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${num + 1}.", fontSize = 13.sp, color = PzColors.muted, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = formatInline(item, inlineCodeBg, accentColor),
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        color = PzColors.text,
                                    )
                                }
                            }
                        }
                    }
                    is MdBlock.CodeBlock -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(PzColors.surface2)
                                .border(1.dp, PzColors.borderSoft, RoundedCornerShape(10.dp))
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = block.code,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = PzColors.text,
                            )
                        }
                    }
                    is MdBlock.Quote -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(PzColors.accent),
                            )
                            Text(
                                text = formatInline(block.text, inlineCodeBg, accentColor),
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                                color = PzColors.text2,
                            )
                        }
                    }
                    is MdBlock.Table -> {
                        MarkdownTable(
                            table = block,
                            codeBg = inlineCodeBg,
                            linkColor = accentColor,
                        )
                    }
                    MdBlock.Rule -> HorizontalDivider(color = PzColors.borderSoft)
                }

                if (streaming && isLast) {
                    StreamingCursor()
                }
            }
        }
    }
}

@Composable
private fun MarkdownTable(
    table: MdBlock.Table,
    codeBg: Color,
    linkColor: Color,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val cellStyle = remember { TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp) }
    val minColumnWidth = 72.dp
    val maxColumnWidth = 220.dp

    val columnWidths = remember(table, measurer, density) {
        List(table.headers.size) { column ->
            var widest = 0
            table.headers.forEach { text ->
                widest = maxOf(widest, measureCellWidth(measurer, text, cellStyle, codeBg, linkColor))
            }
            table.rows.forEach { row ->
                widest = maxOf(
                    widest,
                    measureCellWidth(measurer, row.getOrElse(column) { "" }, cellStyle, codeBg, linkColor),
                )
            }
            with(density) { (widest.toDp() + 20.dp).coerceIn(minColumnWidth, maxColumnWidth) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PzColors.surface2)
            .border(1.dp, PzColors.borderSoft, RoundedCornerShape(10.dp)),
    ) {
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            MarkdownTableRow(
                cells = table.headers,
                widths = columnWidths,
                alignments = table.alignments,
                header = true,
                codeBg = codeBg,
                linkColor = linkColor,
            )
            HorizontalDivider(color = PzColors.borderSoft)
            table.rows.forEachIndexed { index, row ->
                MarkdownTableRow(
                    cells = row,
                    widths = columnWidths,
                    alignments = table.alignments,
                    header = false,
                    codeBg = codeBg,
                    linkColor = linkColor,
                )
                if (index < table.rows.lastIndex) {
                    HorizontalDivider(color = PzColors.borderSoft)
                }
            }
        }
    }
}

@Composable
private fun MarkdownTableRow(
    cells: List<String>,
    widths: List<Dp>,
    alignments: List<MdAlign>,
    header: Boolean,
    codeBg: Color,
    linkColor: Color,
) {
    Row(verticalAlignment = Alignment.Top) {
        widths.forEachIndexed { index, width ->
            val contentAlignment = when (alignments.getOrElse(index) { MdAlign.Left }) {
                MdAlign.Left -> Alignment.TopStart
                MdAlign.Center -> Alignment.TopCenter
                MdAlign.Right -> Alignment.TopEnd
            }
            Box(
                modifier = Modifier
                    .width(width)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = contentAlignment,
            ) {
                Text(
                    text = formatInline(cells.getOrElse(index) { "" }, codeBg, linkColor),
                    fontSize = if (header) 12.sp else 12.5.sp,
                    fontWeight = if (header) FontWeight.SemiBold else FontWeight.Normal,
                    lineHeight = 17.sp,
                    color = PzColors.text,
                )
            }
        }
    }
}

private fun measureCellWidth(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    codeBg: Color,
    linkColor: Color,
): Int = measurer.measure(
    text = formatInline(text, codeBg, linkColor),
    style = style,
    maxLines = 1,
    softWrap = false,
).size.width

@Composable
private fun StreamingCursor() {
    val transition = rememberInfiniteTransition(label = "streamCursor")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "cursorAlpha",
    )
    Box(
        modifier = Modifier
            .width(8.dp)
            .height(14.dp)
            .alpha(alpha)
            .clip(RoundedCornerShape(2.dp))
            .background(PzColors.accent),
    )
}

private fun parseMarkdown(markdown: String): List<MdBlock> {
    val lines = markdown.replace("\r\n", "\n").replace("\r", "\n").split("\n")
    val blocks = mutableListOf<MdBlock>()
    var i = 0
    while (i < lines.size) {
        val trimmed = lines[i].trim()
        if (trimmed.isEmpty()) {
            i++
            continue
        }
        if (trimmed.startsWith("```")) {
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines += lines[i]
                i++
            }
            if (i < lines.size && lines[i].trim().startsWith("```")) i++
            blocks += MdBlock.CodeBlock(codeLines.joinToString("\n"))
            continue
        }
        val table = parseTableAt(lines, i)
        if (table != null) {
            blocks += table.first
            i = table.second
            continue
        }
        val heading = headingRegex.matchEntire(trimmed)
        if (heading != null) {
            blocks += MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2].trim())
            i++
            continue
        }
        if (ruleRegex.matches(trimmed)) {
            blocks += MdBlock.Rule
            i++
            continue
        }
        if (trimmed.startsWith(">")) {
            val quote = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quote += lines[i].trim().removePrefix(">").trimStart()
                i++
            }
            blocks += MdBlock.Quote(quote.joinToString("\n"))
            continue
        }
        if (bulletRegex.matches(trimmed)) {
            val items = mutableListOf<String>()
            while (i < lines.size) {
                val m = bulletRegex.matchEntire(lines[i].trim()) ?: break
                items += m.groupValues[1]
                i++
            }
            blocks += MdBlock.BulletList(items)
            continue
        }
        if (orderedRegex.matches(trimmed)) {
            val items = mutableListOf<String>()
            while (i < lines.size) {
                val m = orderedRegex.matchEntire(lines[i].trim()) ?: break
                items += m.groupValues[1]
                i++
            }
            blocks += MdBlock.OrderedList(items)
            continue
        }
        val para = mutableListOf(lines[i])
        i++
        while (i < lines.size) {
            val next = lines[i].trim()
            if (
                next.isEmpty() ||
                next.startsWith("```") ||
                headingRegex.matches(next) ||
                ruleRegex.matches(next) ||
                next.startsWith(">") ||
                bulletRegex.matches(next) ||
                orderedRegex.matches(next) ||
                parseTableAt(lines, i) != null
            ) {
                break
            }
            para += lines[i]
            i++
        }
        blocks += MdBlock.Paragraph(para.joinToString("\n"))
    }
    return blocks
}

private fun parseTableAt(lines: List<String>, start: Int): Pair<MdBlock.Table, Int>? {
    if (start + 1 >= lines.size) return null
    if ('|' !in lines[start]) return null

    val headers = splitTableRow(lines[start])
    if (headers.isEmpty() || headers.all { it.isEmpty() }) return null

    val delimiterCells = splitTableRow(lines[start + 1])
    if (delimiterCells.size != headers.size) return null
    if (delimiterCells.any { !tableDelimiterCellRegex.matches(it) }) return null

    val alignments = delimiterCells.map { cell ->
        when {
            cell.startsWith(":") && cell.endsWith(":") -> MdAlign.Center
            cell.endsWith(":") -> MdAlign.Right
            else -> MdAlign.Left
        }
    }

    val rows = mutableListOf<List<String>>()
    var i = start + 2
    while (i < lines.size) {
        val trimmed = lines[i].trim()
        if (trimmed.isEmpty() || '|' !in trimmed) break
        val cells = splitTableRow(trimmed)
        rows += headers.indices.map { index -> cells.getOrElse(index) { "" } }
        i++
    }

    return MdBlock.Table(headers, alignments, rows) to i
}

private fun splitTableRow(line: String): List<String> {
    var source = line.trim()
    if (source.startsWith("|")) source = source.drop(1)
    if (source.endsWith("|") && !source.endsWith("\\|")) source = source.dropLast(1)

    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var inCode = false
    var escaped = false

    for (ch in source) {
        if (escaped) {
            if (ch != '|') current.append('\\')
            current.append(ch)
            escaped = false
            continue
        }
        when (ch) {
            '\\' -> escaped = true
            '`' -> {
                inCode = !inCode
                current.append(ch)
            }
            '|' -> {
                if (inCode) {
                    current.append(ch)
                } else {
                    cells += current.toString().trim().replace("\\|", "|")
                    current.setLength(0)
                }
            }
            else -> current.append(ch)
        }
    }
    cells += current.toString().trim().replace("\\|", "|")
    return cells
}

private fun formatInline(
    text: String,
    codeBg: Color,
    linkColor: Color,
): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (match in inlineRegex.findAll(text)) {
        if (match.range.first > last) {
            append(text.substring(last, match.range.first))
        }
        val raw = match.value
        when {
            raw.startsWith("`") && raw.endsWith("`") -> {
                pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, background = codeBg))
                append(" ${raw.drop(1).dropLast(1)} ")
                pop()
            }
            (raw.startsWith("**") && raw.endsWith("**")) || (raw.startsWith("__") && raw.endsWith("__")) -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(raw.drop(2).dropLast(2))
                pop()
            }
            (raw.startsWith("*") && raw.endsWith("*")) || (raw.startsWith("_") && raw.endsWith("_")) -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(raw.drop(1).dropLast(1))
                pop()
            }
            raw.startsWith("[") -> {
                val sep = raw.indexOf("](")
                if (sep > 0) {
                    pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                    append(raw.substring(1, sep))
                    pop()
                } else {
                    append(raw)
                }
            }
            else -> append(raw)
        }
        last = match.range.last + 1
    }
    if (last < text.length) {
        append(text.substring(last))
    }
}
