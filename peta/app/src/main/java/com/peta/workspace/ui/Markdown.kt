package com.peta.workspace.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peta.workspace.ui.theme.LocalPetaColors

private sealed class MdBlock {
    data class Code(val lang: String, val code: String) : MdBlock()
    data class TextBlock(val text: String) : MdBlock()
}

private fun parseBlocks(src: String): List<MdBlock> {
    val lines = src.replace("\r\n", "\n").split("\n")
    val out = mutableListOf<MdBlock>()
    var i = 0
    val buf = StringBuilder()
    fun flush() {
        if (buf.isNotBlank()) out.add(MdBlock.TextBlock(buf.toString().trimEnd()))
        buf.clear()
    }
    while (i < lines.size) {
        val line = lines[i]
        if (line.trimStart().startsWith("```")) {
            flush()
            val lang = line.trim().removePrefix("```").trim()
            val code = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trimStart().startsWith("```")) {
                code.appendLine(lines[i]); i++
            }
            out.add(MdBlock.Code(lang, code.toString().trimEnd()))
        } else {
            buf.appendLine(line)
        }
        i++
    }
    flush()
    return out
}

private fun inline(text: String, base: Color, accent: Color, codeBg: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = text.length
    while (i < n) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text.substring(i + 2, end)) }
                    i = end + 2
                } else { append("**"); i += 2 }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i) {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, color = accent)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else { append('`'); i++ }
            }
            text.startsWith("http://", i) || text.startsWith("https://", i) -> {
                var end = i
                while (end < n && !text[end].isWhitespace() && text[end] !in "<>\"") end++
                withStyle(SpanStyle(color = accent)) { append(text.substring(i, end)) }
                i = end
            }
            text[i] == '*' && i + 1 < n && text[i + 1] != ' ' -> {
                val end = text.indexOf('*', i + 1)
                if (end > i) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(text.substring(i + 1, end)) }
                    i = end + 1
                } else { append('*'); i++ }
            }
            else -> { append(text[i]); i++ }
        }
    }
}

@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalPetaColors.current.text,
    fontSize: Float = 15f
) {
    val colors = LocalPetaColors.current
    Column(modifier) {
        for (block in parseBlocks(text)) {
            when (block) {
                is MdBlock.Code -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .background(colors.codeBg, RoundedCornerShape(10.dp))
                            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        if (block.lang.isNotBlank()) {
                            Text(block.lang, color = colors.subtext, fontSize = 11.sp, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            Text(
                                block.code,
                                color = colors.text,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
                is MdBlock.TextBlock -> {
                    for (line in block.text.split("\n")) {
                        val t = line.trimEnd()
                        when {
                            t.startsWith("### ") -> Text(
                                inline(t.removePrefix("### "), color, colors.accent, colors.codeBg),
                                color = color, fontSize = (fontSize + 1).sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                            )
                            t.startsWith("## ") -> Text(
                                inline(t.removePrefix("## "), color, colors.accent, colors.codeBg),
                                color = color, fontSize = (fontSize + 3).sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                            )
                            t.startsWith("# ") -> Text(
                                inline(t.removePrefix("# "), color, colors.accent, colors.codeBg),
                                color = color, fontSize = (fontSize + 5).sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                            )
                            t.matches(Regex("""^\s*[-*•] .*""")) -> Text(
                                inline("• " + t.trimStart().drop(2), color, colors.accent, colors.codeBg),
                                color = color, fontSize = fontSize.sp, lineHeight = (fontSize + 7).sp,
                                modifier = Modifier.padding(start = 4.dp, top = 1.dp, bottom = 1.dp)
                            )
                            t.matches(Regex("""^\s*\d+\. .*""")) -> Text(
                                inline(t.trimStart(), color, colors.accent, colors.codeBg),
                                color = color, fontSize = fontSize.sp, lineHeight = (fontSize + 7).sp,
                                modifier = Modifier.padding(start = 4.dp, top = 1.dp, bottom = 1.dp)
                            )
                            t.isBlank() -> Text("", fontSize = (fontSize / 2).sp)
                            else -> Text(
                                inline(t, color, colors.accent, colors.codeBg),
                                color = color, fontSize = fontSize.sp, lineHeight = (fontSize + 7).sp,
                                modifier = Modifier.padding(vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
