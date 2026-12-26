package com.chatgpt.chattpg.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.ui.theme.ChatColors
import com.chatgpt.chattpg.ui.theme.LocalChatColors

sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class ListBlock(val items: List<String>, val ordered: Boolean, val start: Int = 1) : MdBlock
    data class Quote(val lines: List<String>) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock
    data object Divider : MdBlock
}

object MarkdownParser {

    fun parseBlocks(markdown: String): List<MdBlock> {
        val lines = markdown.replace("\r\n", "\n").split("\n")
        val blocks = mutableListOf<MdBlock>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> i++

                trimmed.startsWith("```") -> {
                    val lang = trimmed.removePrefix("```").trim()
                    val codeLines = mutableListOf<String>()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith("```")) {
                        codeLines.add(lines[i])
                        i++
                    }
                    if (i < lines.size) i++
                    blocks.add(MdBlock.CodeBlock(lang.ifEmpty { "text" }, codeLines.joinToString("\n")))
                }

                Regex("^#{1,6}\\s+.*").matches(trimmed) -> {
                    val level = trimmed.takeWhile { it == '#' }.length
                    blocks.add(MdBlock.Heading(level, trimmed.drop(level).trim()))
                    i++
                }

                trimmed == "---" || trimmed == "***" || trimmed == "___" -> {
                    blocks.add(MdBlock.Divider)
                    i++
                }

                trimmed.startsWith(">") -> {
                    val quoteLines = mutableListOf<String>()
                    while (i < lines.size && lines[i].trim().startsWith(">")) {
                        quoteLines.add(lines[i].trim().removePrefix(">").trimStart())
                        i++
                    }
                    blocks.add(MdBlock.Quote(quoteLines))
                }

                looksLikeTable(lines, i) -> {
                    val headers = splitTableRow(lines[i])
                    i += 2
                    val rows = mutableListOf<List<String>>()
                    while (i < lines.size && lines[i].contains("|") && lines[i].trim().isNotEmpty()) {
                        rows.add(splitTableRow(lines[i]))
                        i++
                    }
                    blocks.add(MdBlock.Table(headers, rows))
                }

                isListItem(line) -> {
                    val ordered = Regex("^\\s*\\d+[.)]\\s+").containsMatchIn(line)
                    val items = mutableListOf<String>()
                    var start = 1
                    if (ordered) {
                        start = Regex("^\\s*(\\d+)[.)]\\s+").find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                    }
                    while (i < lines.size && isListItem(lines[i])) {
                        val raw = lines[i].trim()
                            .replace(Regex("^[-*+]\\s+"), "")
                            .replace(Regex("^\\d+[.)]\\s+"), "")
                        items.add(raw)
                        i++
                    }
                    blocks.add(MdBlock.ListBlock(items, ordered, start))
                }

                else -> {
                    val para = StringBuilder()
                    while (i < lines.size && lines[i].trim().isNotEmpty() &&
                        !lines[i].trim().startsWith("```") &&
                        !Regex("^#{1,6}\\s+").containsMatchIn(lines[i].trim()) &&
                        !lines[i].trim().startsWith(">") &&
                        !isListItem(lines[i]) &&
                        !looksLikeTable(lines, i)
                    ) {
                        if (para.isNotEmpty()) para.append('\n')
                        para.append(lines[i].trim())
                        i++
                    }
                    if (para.isNotEmpty()) blocks.add(MdBlock.Paragraph(para.toString()))
                    else i++
                }
            }
        }
        return blocks
    }

    private fun isListItem(line: String): Boolean =
        Regex("^\\s*([-*+]|\\d+[.)])\\s+.*").matches(line)

    private fun looksLikeTable(lines: List<String>, index: Int): Boolean {
        if (index + 1 >= lines.size) return false
        val l1 = lines[index].trim()
        val l2 = lines[index + 1].trim()
        return l1.contains("|") && Regex("^\\|?[\\s:\\-|]+\\|?$").matches(l2) && l2.contains("-")
    }

    private fun splitTableRow(row: String): List<String> =
        row.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }

    fun inline(text: String, colors: ChatColors, baseColor: Color = colors.textPrimary): AnnotatedString = buildAnnotatedString {
        var i = 0
        val n = text.length
        while (i < n) {
            when {
                text.startsWith("**", i) || text.startsWith("__", i) -> {
                    val marker = text.substring(i, i + 2)
                    val end = text.indexOf(marker, i + 2)
                    if (end > i + 2) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = baseColor)) {
                            append(inline(text.substring(i + 2, end), colors, baseColor))
                        }
                        i = end + 2
                    } else {
                        append(text[i]); i++
                    }
                }

                text.startsWith("~~", i) -> {
                    val end = text.indexOf("~~", i + 2)
                    if (end > i + 2) {
                        withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = colors.textSecondary)) {
                            append(text.substring(i + 2, end))
                        }
                        i = end + 2
                    } else { append(text[i]); i++ }
                }

                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i + 1) {
                        val bg = if (colors.isDark) Color(0xFF2B2B30) else Color(0xFFEAEAEF)
                        withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 13.5.sp, color = Color(0xFFF0883E), background = bg)) {
                            append(" ${text.substring(i + 1, end)} ")
                        }
                        i = end + 1
                    } else { append(text[i]); i++ }
                }

                text[i] == '[' -> {
                    val closeBracket = text.indexOf(']', i + 1)
                    if (closeBracket > i && closeBracket + 1 < n && text[closeBracket + 1] == '(') {
                        val closeParen = text.indexOf(')', closeBracket + 2)
                        if (closeParen > closeBracket) {
                            val label = text.substring(i + 1, closeBracket)
                            val url = text.substring(closeBracket + 2, closeParen)
                            pushStringAnnotation("URL", url)
                            withStyle(SpanStyle(color = colors.accent, textDecoration = TextDecoration.Underline)) {
                                append(label)
                            }
                            pop()
                            i = closeParen + 1
                        } else { append(text[i]); i++ }
                    } else { append(text[i]); i++ }
                }

                text[i] == '*' || text[i] == '_' -> {
                    val marker = text[i]
                    val end = text.indexOf(marker, i + 1)
                    if (end > i + 1) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(text.substring(i + 1, end))
                        }
                        i = end + 1
                    } else { append(text[i]); i++ }
                }

                else -> { append(text[i]); i++ }
            }
        }
    }

    private val kotlinKeywords = setOf(
        "fun", "val", "var", "class", "object", "interface", "import", "package", "return", "if", "else",
        "for", "while", "when", "in", "is", "as", "true", "false", "null", "this", "super", "private",
        "public", "internal", "protected", "override", "suspend", "data", "sealed", "abstract", "companion",
        "init", "constructor", "by", "lazy", "def", "from", "print", "println", "range", "lambda"
    )

    fun highlightCode(code: String, language: String, colors: ChatColors): AnnotatedString = buildAnnotatedString {
        val isPython = language.contains("py", ignoreCase = true)
        val baseColor = if (colors.isDark) Color(0xFFE6E6EB) else Color(0xFF24292E)
        val keywordColor = if (colors.isDark) Color(0xFFFF7B72) else Color(0xFFD73A49)
        val stringColor = if (colors.isDark) Color(0xFFA5D6FF) else Color(0xFF032F62)
        val commentColor = if (colors.isDark) Color(0xFF8B949E) else Color(0xFF6A737D)
        val numberColor = if (colors.isDark) Color(0xFF79C0FF) else Color(0xFF005CC5)
        val funcColor = if (colors.isDark) Color(0xFFD2A8FF) else Color(0xFF6F42C1)

        val lines = code.split("\n")
        lines.forEachIndexed { lineIndex, line ->
            var pos = 0
            while (pos < line.length) {
                val rest = line.substring(pos)
                when {
                    rest.startsWith("//") || (isPython && rest.startsWith("#")) -> {
                        withStyle(SpanStyle(color = commentColor)) { append(rest) }
                        pos = line.length
                    }
                    rest.startsWith("/*") -> {
                        val close = rest.indexOf("*/")
                        val end = if (close >= 0) pos + close + 2 else line.length
                        withStyle(SpanStyle(color = commentColor)) { append(line.substring(pos, end)) }
                        pos = end
                    }
                    rest.startsWith("\"") || rest.startsWith("'") -> {
                        val q = rest[0]
                        var end = pos + 1
                        while (end < line.length && line[end] != q) {
                            if (line[end] == '\\') end++
                            end++
                        }
                        end = (end + 1).coerceAtMost(line.length)
                        withStyle(SpanStyle(color = stringColor)) { append(line.substring(pos, end)) }
                        pos = end
                    }
                    rest.startsWith("@") -> {
                        val m = Regex("^@[A-Za-z0-9_]+").find(rest)
                        if (m != null) {
                            withStyle(SpanStyle(color = keywordColor)) { append(m.value) }
                            pos += m.value.length
                        } else { withStyle(SpanStyle(color = baseColor)) { append(rest[0]) }; pos++ }
                    }
                    rest[0].isLetter() || rest[0] == '_' -> {
                        val m = Regex("^[A-Za-z_][A-Za-z0-9_]*").find(rest)
                        if (m != null) {
                            val word = m.value
                            val afterIdx = pos + word.length
                            val isCall = afterIdx < line.length && line[afterIdx] == '('
                            val color = when {
                                word in kotlinKeywords || (isPython && word in setOf("for", "in", "while", "return", "True", "False", "None", "and", "or", "not")) -> keywordColor
                                isCall -> funcColor
                                else -> baseColor
                            }
                            withStyle(SpanStyle(color = color, fontWeight = if (word in kotlinKeywords) FontWeight.SemiBold else FontWeight.Normal)) {
                                append(word)
                            }
                            pos = afterIdx
                        } else {
                            withStyle(SpanStyle(color = baseColor)) { append(rest[0]) }
                            pos++
                        }
                    }
                    rest[0].isDigit() -> {
                        val m = Regex("^[0-9]+(\\.[0-9]+)?").find(rest)
                        if (m != null) {
                            withStyle(SpanStyle(color = numberColor)) { append(m.value) }
                            pos += m.value.length
                        } else {
                            withStyle(SpanStyle(color = baseColor)) { append(rest[0]) }
                            pos++
                        }
                    }
                    else -> {
                        withStyle(SpanStyle(color = baseColor)) { append(rest[0]) }
                        pos++
                    }
                }
            }
            if (lineIndex < lines.lastIndex) append('\n')
        }
    }
}

@Composable
fun MarkdownContent(
    markdown: String,
    modifier: Modifier = Modifier,
    showCursor: Boolean = false,
    fontSizeSp: Float = 16f
) {
    val colors = LocalChatColors.current
    val context = LocalContext.current
    val blocks = remember(markdown) { MarkdownParser.parseBlocks(markdown) }

    Column(modifier = modifier.fillMaxWidth()) {
        blocks.forEachIndexed { index, block ->
            val isLast = index == blocks.lastIndex
            when (block) {
                is MdBlock.Heading -> {
                    val size = when (block.level) {
                        1 -> 22f
                        2 -> 20f
                        3 -> 18f
                        else -> 17f
                    }
                    Text(
                        text = MarkdownParser.inline(block.text, colors),
                        color = colors.textPrimary,
                        fontSize = size.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = (size * 1.38f).sp,
                        modifier = Modifier.padding(top = if (index == 0) 0.dp else 12.dp, bottom = 6.dp)
                    )
                }

                is MdBlock.Paragraph -> {
                    InlineRichText(
                        text = block.text + if (isLast && showCursor) "  ●" else "",
                        baseSize = fontSizeSp,
                        showCursor = isLast && showCursor,
                        onLink = { url -> openUrl(context, url) },
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                is MdBlock.CodeBlock -> {
                    CodeBlockCard(block, colors)
                    Spacer(Modifier.height(8.dp))
                }

                is MdBlock.ListBlock -> {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        block.items.forEachIndexed { idx, item ->
                            Row(modifier = Modifier.padding(vertical = 3.dp)) {
                                if (item.startsWith("[x] ") || item.startsWith("[X] ")) {
                                    Text("✅", fontSize = 13.sp, modifier = Modifier.padding(end = 8.dp, top = 2.dp))
                                } else if (item.startsWith("[ ] ")) {
                                    Text("⬜", fontSize = 13.sp, modifier = Modifier.padding(end = 8.dp, top = 2.dp))
                                } else {
                                    Text(
                                        text = if (block.ordered) "${block.start + idx}." else "•",
                                        color = colors.textPrimary,
                                        fontSize = fontSizeSp.sp,
                                        fontWeight = if (block.ordered) FontWeight.SemiBold else FontWeight.Bold,
                                        modifier = Modifier.width(22.dp)
                                    )
                                }
                                val clean = item.removePrefix("[x] ").removePrefix("[X] ").removePrefix("[ ] ")
                                Text(
                                    text = MarkdownParser.inline(clean, colors),
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.55f).sp,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }

                is MdBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .padding(vertical = 6.dp)
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .background(
                                color = if (colors.isDark) Color(0xFF141416) else Color(0xFFF6F6F8),
                                shape = RoundedCornerShape(10.dp)
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .fillMaxHeight()
                                .background(colors.accent, RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp))
                        )
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            block.lines.forEach { qLine ->
                                InlineRichText(
                                    text = qLine,
                                    baseSize = fontSizeSp - 0.5f,
                                    baseColor = colors.textSecondary,
                                    onLink = { url -> openUrl(context, url) }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }

                is MdBlock.Table -> {
                    Box(
                        modifier = Modifier
                            .padding(vertical = 8.dp)
                            .fillMaxWidth()
                            .border(1.dp, colors.divider, RoundedCornerShape(12.dp))
                            .background(colors.codeBg, RoundedCornerShape(12.dp))
                            .horizontalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        Column {
                            TableRow(block.headers, colors, isHeader = true, baseSize = fontSizeSp)
                            Box(Modifier.width((block.headers.size.coerceAtLeast(1) * 132).dp).height(1.dp).background(colors.divider))
                            block.rows.forEach { row ->
                                TableRow(row, colors, isHeader = false, baseSize = fontSizeSp)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }

                MdBlock.Divider -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp)
                            .height(1.dp)
                            .background(colors.divider)
                    )
                }
            }
        }
    }
}

@Composable
private fun TableRow(cells: List<String>, colors: ChatColors, isHeader: Boolean, baseSize: Float) {
    Row {
        cells.forEach { cell ->
            Text(
                text = MarkdownParser.inline(cell, colors),
                color = colors.textPrimary,
                fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                fontSize = (baseSize - 1f).sp,
                lineHeight = ((baseSize - 1f) * 1.4f).sp,
                modifier = Modifier
                    .width(132.dp)
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
private fun InlineRichText(
    text: String,
    baseSize: Float,
    showCursor: Boolean = false,
    baseColor: Color = LocalChatColors.current.textPrimary,
    onLink: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalChatColors.current
    val annotated = remember(text, colors, baseColor) { MarkdownParser.inline(text, colors, baseColor) }
    androidx.compose.foundation.text.ClickableText(
        text = annotated,
        modifier = modifier,
        style = androidx.compose.ui.text.TextStyle(
            color = baseColor,
            fontSize = baseSize.sp,
            lineHeight = (baseSize * 1.62f).sp
        ),
        onClick = { offset ->
            annotated.getStringAnnotations(tag = "URL", start = offset, end = offset)
                .firstOrNull()?.let { onLink(it.item) }
        }
    )
}

@Composable
private fun CodeBlockCard(block: MdBlock.CodeBlock, colors: ChatColors) {
    val context = LocalContext.current
    var copied by remember(block.code) { mutableStateOf(false) }
    val highlighted = remember(block.code, block.language, colors) {
        MarkdownParser.highlightCode(block.code, block.language, colors)
    }
    Column(
        modifier = Modifier
            .padding(vertical = 6.dp)
            .fillMaxWidth()
            .border(1.dp, colors.divider, RoundedCornerShape(14.dp))
            .background(colors.codeBg, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.codeHeader, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = block.language,
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("code", block.code))
                        copied = true
                        Toast.makeText(context, "代码已复制", Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = "复制代码",
                    tint = if (copied) Color(0xFF4ADE80) else colors.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (copied) "已复制" else "复制",
                    color = if (copied) Color(0xFF4ADE80) else colors.textSecondary,
                    fontSize = 12.sp
                )
            }
        }
        Box(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            Text(
                text = highlighted,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 20.sp
            )
        }
    }
    LaunchedEffectCopyReset(copied) { copied = false }
}

@Composable
private fun LaunchedEffectCopyReset(active: Boolean, onReset: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(active) {
        if (active) {
            kotlinx.coroutines.delay(2000)
            onReset()
        }
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, "无法打开链接", Toast.LENGTH_SHORT).show()
    }
}
