package com.codr.app.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.codr.app.ui.theme.Extra

private class Spec(val keywords: Set<String>, val token: Regex)

private fun words(s: String) = s.split(" ").filter { it.isNotBlank() }.toSet()

private const val NUM = """\b(?:0x[0-9a-fA-F_]+|\d[\d_]*(?:\.\d+)?(?:[eE][+-]?\d+)?)\b"""
private const val WORD = """[A-Za-z_][A-Za-z0-9_]*"""
private const val C_COMMENT = """//[^\n]*|/\*[\s\S]*?(?:\*/|$)"""
private const val DQ = """"(?:\\.|[^"\\\n])*"?"""
private const val SQ = """'(?:\\.|[^'\\\n])*'?"""

private val specs: Map<String, Spec> = mapOf(
    "luau" to Spec(
        words("and break do else elseif end false for function if in local nil not or repeat return then true until while continue type export self"),
        Regex("""(?<c>--\[(=*)\[[\s\S]*?(?:\]\2\]|$)|--[^\n]*)|(?<s>\[(=*)\[[\s\S]*?(?:\]\4\]|$)|$DQ|$SQ|`(?:\\.|[^`\\])*`?)|(?<n>$NUM)|(?<w>$WORD)"""),
    ),
    "python" to Spec(
        words("False None True and as assert async await break class continue def del elif else except finally for from global if import in is lambda nonlocal not or pass raise return try while with yield self print"),
        Regex("""(?<c>#[^\n]*)|(?<s>[rbfRBF]{0,2}(?:""${'"'}[\s\S]*?(?:""${'"'}|$)|'''[\s\S]*?(?:'''|$)|$DQ|$SQ))|(?<n>$NUM)|(?<w>$WORD)"""),
    ),
    "gdscript" to Spec(
        words("and as assert await break class class_name const continue elif else enum extends false for func if in is match not null or pass preload return self setget signal static super true var void when while export onready print"),
        Regex("""(?<c>#[^\n]*)|(?<s>[&^r]?(?:""${'"'}[\s\S]*?(?:""${'"'}|$)|$DQ|$SQ))|(?<n>$NUM)|(?<w>$WORD)"""),
    ),
    "javascript" to Spec(
        words("async await break case catch class const continue default delete do else export extends false finally for function if import in instanceof let new null of return static super switch this throw true try typeof undefined var void while yield get set"),
        Regex("""(?<c>$C_COMMENT)|(?<s>$DQ|$SQ|`(?:\\.|[^`\\])*`?)|(?<n>$NUM)|(?<w>$WORD)"""),
    ),
    "java" to Spec(
        words("abstract boolean break byte case catch char class continue default do double else enum extends final finally float for if implements import instanceof int interface long new null package private protected public return short static super switch this throw throws true false try var void while String record"),
        Regex("""(?<c>$C_COMMENT)|(?<s>$DQ|$SQ)|(?<n>$NUM)|(?<w>$WORD)"""),
    ),
    "cpp" to Spec(
        words("auto bool break case catch char class const constexpr continue default delete do double else enum explicit false float for if include inline int long namespace new nullptr override private protected public return short signed sizeof static struct switch template this throw true try typename unsigned using virtual void while std"),
        Regex("""(?<c>$C_COMMENT|#[a-z]+)|(?<s>$DQ|$SQ|<[a-z_]+>)|(?<n>$NUM)|(?<w>$WORD)"""),
    ),
    "csharp" to Spec(
        words("abstract as async await base bool break case catch class const continue decimal default do double else enum false finally float for foreach get if in int interface internal is long namespace new null object out override private protected public readonly record return set static string struct switch this throw true try using var virtual void while"),
        Regex("""(?<c>$C_COMMENT)|(?<s>\$?$DQ|$SQ)|(?<n>$NUM)|(?<w>$WORD)"""),
    ),
)

private val htmlToken = Regex(
    """(?<c><!--[\s\S]*?(?:-->|$)|/\*[\s\S]*?(?:\*/|$))|(?<s>$DQ|$SQ)|(?<t></?[A-Za-z][A-Za-z0-9-]*|/?>|<!DOCTYPE)|(?<p>[a-z-]+(?=\s*:[^:]))|(?<n>#[0-9a-fA-F]{3,8}\b|$NUM(?:px|rem|em|%|fr|vh|vw)?)"""
)

fun highlight(code: String, language: String, c: Extra): AnnotatedString {
    val kw = SpanStyle(color = c.keyword)
    val str = SpanStyle(color = c.string)
    val num = SpanStyle(color = c.number)
    val com = SpanStyle(color = c.comment, fontStyle = FontStyle.Italic)
    val call = SpanStyle(color = c.call)
    return buildAnnotatedString {
        append(code)
        if (language == "html") {
            for (m in htmlToken.findAll(code)) {
                val style = when {
                    m.groups["c"] != null -> com
                    m.groups["s"] != null -> str
                    m.groups["t"] != null -> kw
                    m.groups["p"] != null -> call
                    else -> num
                }
                addStyle(style, m.range.first, m.range.last + 1)
            }
            return@buildAnnotatedString
        }
        val spec = specs[language] ?: return@buildAnnotatedString
        for (m in spec.token.findAll(code)) {
            val r = m.range
            when {
                m.groups["c"] != null -> addStyle(com, r.first, r.last + 1)
                m.groups["s"] != null -> addStyle(str, r.first, r.last + 1)
                m.groups["n"] != null -> addStyle(num, r.first, r.last + 1)
                else -> {
                    val w = m.value
                    if (w in spec.keywords) {
                        addStyle(kw, r.first, r.last + 1)
                    } else {
                        // identifier followed by "(" is a call
                        var i = r.last + 1
                        while (i < code.length && code[i] == ' ') i++
                        if (i < code.length && code[i] == '(') addStyle(call, r.first, r.last + 1)
                    }
                }
            }
        }
    }
}

class HighlightTransformation(private val language: String, private val colors: Extra) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(highlight(text.text, language, colors), OffsetMapping.Identity)

    override fun equals(other: Any?) =
        other is HighlightTransformation && other.language == language && other.colors == colors

    override fun hashCode() = language.hashCode() * 31 + colors.hashCode()
}
