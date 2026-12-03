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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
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
    data object Rule : MdBlock
}

private val inlineRegex = Regex(
    """(`[^`\n]+`|\*\*[^*\n]+\*\*|__[^_\n]+__|\*[^*\n]+\*|_[^_\n]+_|\[[^\]\n]+\]\(https?://[^\s)]+\))"""
)
private val headingRegex = Regex("""^(#{1,4})\s+(.+)$""")
private val ruleRegex = Regex("""^(-{3,}|\*{3,}|_{3,})$""")
private val bulletRegex = Regex("""^[-*+]\s+(.+)$""")
private val orderedRegex = Regex("""^\d+[.)]\s+(.+)$""")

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
                orderedRegex.matches(next)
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
