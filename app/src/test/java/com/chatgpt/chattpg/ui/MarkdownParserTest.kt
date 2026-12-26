package com.chatgpt.chattpg.ui

import androidx.compose.ui.text.font.FontWeight
import com.chatgpt.chattpg.ui.components.MarkdownParser
import com.chatgpt.chattpg.ui.components.MdBlock
import com.chatgpt.chattpg.ui.theme.DarkChatColors
import com.chatgpt.chattpg.ui.theme.LightChatColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {
    @Test fun preservesEveryStreamingPrefixIncludingIncompleteEscapesAndComments() {
        val code = "@Test\nfun 示例() = call(42.5, \"引号\\\"🙂\") /* 注释 */\n// 结束\n"
        for (end in 0..code.length) {
            val prefix = code.take(end)
            val result = MarkdownParser.highlightCode(prefix, "kotlin", DarkChatColors)
            assertEquals(prefix, result.text)
            assertTrue(result.spanStyles.all { it.start < it.end && it.end <= end })
        }
        val result = MarkdownParser.highlightCode(code, "kotlin", LightChatColors)
        val tokens = result.spanStyles.drop(1).map { code.substring(it.start, it.end) }
        assertEquals(listOf("@Test", "fun", "call", "42.5", "\"引号\\\"🙂\"", "/* 注释 */", "// 结束"), tokens)
        assertEquals(FontWeight.SemiBold, result.spanStyles.single { it.start == code.indexOf("fun") }.item.fontWeight)
    }

    @Test fun longPlainTextDoesNotCreateAStylePerCharacter() {
        val text = "中文 + ".repeat(4000)
        val result = MarkdownParser.highlightCode(text, "text", DarkChatColors)
        assertEquals(text, result.text)
        assertEquals(1, result.spanStyles.size)
    }

    @Test fun listsTablesAndUnfinishedCodeFenceRemainSeparate() {
        val markdown = "## 例子\r\n3. 甲\n4. 乙\n\n| A | B |\n|---|---|\n| 1 | 2 |\n\n```py\nprint(1) # 未完成"
        assertEquals(
            listOf(
                MdBlock.Heading(2, "例子"),
                MdBlock.ListBlock(listOf("甲", "乙"), ordered = true, start = 3),
                MdBlock.Table(listOf("A", "B"), listOf(listOf("1", "2"))),
                MdBlock.CodeBlock("py", "print(1) # 未完成")
            ),
            MarkdownParser.parseBlocks(markdown)
        )
    }
}
