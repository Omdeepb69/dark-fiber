package dev.darkfiber.ui

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.darkfiber.R

/** The twelve strands of a fibre cable, in the order and colours of the TIA-598 standard that technicians splice by. */
data class Strand(val n: Int, val fiber: String, val name: String, val line: String, val color: Color, val ink: Color)
private val W = Color.White; private val K = Color(0xFF0B0B0C)
val STRANDS = listOf(
    Strand(1, "Blue", "One machine", "What a computer can do in a second, and what makes it wait.", Color(0xFF0A3FC2), W),
    Strand(2, "Orange", "The wire", "How bytes cross a network, and what the distance costs.", Color(0xFFFF7A14), K),
    Strand(3, "Green", "Covise", "Draw a system, run it, watch it live, and break it on purpose.", Color(0xFF087242), W),
    Strand(4, "Brown", "Storage engines", "How a database keeps its promise after the power fails.", Color(0xFF6F3B1E), W),
    Strand(5, "Slate", "Load", "Queues, concurrency, and why everything gets slow at once.", Color(0xFF4B5B6A), W),
    Strand(6, "White", "Contracts", "APIs, identity, and requests that are safe to send twice.", Color(0xFFF1F3F4), K),
    Strand(7, "Red", "Failure", "Everything breaks. Decide in advance how.", Color(0xFFCB1F2B), W),
    Strand(8, "Black", "Copies", "Caches, replicas and CDNs, and the price of a second copy.", Color(0xFF131416), W),
    Strand(9, "Yellow", "Messages", "Queues, logs, events, and doing work later without losing it.", Color(0xFFFFD21A), K),
    Strand(10, "Violet", "Agreement", "Time, order, and getting machines to decide one thing.", Color(0xFF5E2BA8), W),
    Strand(11, "Rose", "Splitting", "Data too big for one machine, and transactions across many.", Color(0xFFFF93B0), K),
    Strand(12, "Aqua", "Production", "Running it for years: objectives, rollouts, regions, cost.", Color(0xFF1CC8CE), K),
)
fun strand(n: Int) = STRANDS[(n - 1).coerceIn(0, 11)]

fun contrast(a: Color, b: Color): Float { val x = a.luminance() + .05f; val y = b.luminance() + .05f; return if (x > y) x / y else y / x }

/** The colours of one screen: a reading surface faintly tinted by its strand, and the strand at full strength. */
data class Ink(val dark: Boolean, val strand: Strand, val paper: Color, val ink: Color, val soft: Color, val hair: Color, val wash: Color, val accent: Color, val good: Color, val bad: Color) { val ground get() = strand.color; val onGround get() = strand.ink }
fun inkFor(s: Strand, dark: Boolean): Ink {
    val paper = if (dark) lerp(Color(0xFF0E0F11), s.color, if (s.n == 6) .015f else .07f) else lerp(Color(0xFFFCFDFD), s.color, if (s.n == 8) .02f else .035f); val ink = if (dark) Color(0xFFF1F2F3) else Color(0xFF101113)
    fun readable(c: Color): Color { var x = c; var i = 0; while (contrast(x, paper) < 4.6f && i++ < 24) x = lerp(x, ink, .08f); return x }
    return Ink(dark, s, paper, ink, readable(lerp(ink, paper, .36f)), lerp(ink, paper, .82f), lerp(paper, s.color.let { if (s.n == 6 || s.n == 8) ink else it }, if (dark) .16f else .10f), readable(if (s.n == 6 || s.n == 8) lerp(ink, paper, .12f) else if (dark && s.n == 5) Color(0xFFB4C6D8) else s.color), readable(Color(0xFF0B8A50)), readable(Color(0xFFD42A36)))
}
val LocalInk = staticCompositionLocalOf { inkFor(STRANDS[0], false) }
val LocalMotion = staticCompositionLocalOf { true }

@OptIn(ExperimentalTextApi::class)
private fun arch(weight: Int, width: Float) = Font(R.font.archivo, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)))
@OptIn(ExperimentalTextApi::class)
private fun lit(weight: Int, italic: Boolean, opsz: Float) = Font(if (italic) R.font.literata_i else R.font.literata, FontWeight(weight), if (italic) FontStyle.Italic else FontStyle.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("opsz", opsz)))
@OptIn(ExperimentalTextApi::class)
private fun code(weight: Int) = Font(R.font.mcode, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(100f)))

val Display = FontFamily(arch(800, 84f))
val Sans = FontFamily(arch(450, 100f), arch(650, 100f), arch(800, 100f))
val Serif = FontFamily(lit(400, false, 14f), lit(700, false, 14f), lit(400, true, 14f), lit(700, true, 14f))
val Mono = FontFamily(code(400), code(600))

private val trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
object Type {
    fun head(size: Int) = TextStyle(fontFamily = Display, fontWeight = FontWeight(800), fontSize = size.sp, lineHeight = (size * 1.0f).sp, letterSpacing = (if (size > 30) -.014 else .004).em, lineBreak = LineBreak.Heading, lineHeightStyle = trim)
    val poster = head(52); val title = head(38); val h2 = head(26); val h3 = head(20)
    /** A question of several lines: the same face with room to read. */
    val q = head(20).copy(lineHeight = 25.sp)
    val body = TextStyle(fontFamily = Serif, fontWeight = FontWeight(400), fontSize = 17.5.sp, lineHeight = 27.5.sp, lineBreak = LineBreak.Paragraph, lineHeightStyle = trim)
    val small = TextStyle(fontFamily = Sans, fontWeight = FontWeight(450), fontSize = 14.5.sp, lineHeight = 20.sp, lineHeightStyle = trim)
    val ui = TextStyle(fontFamily = Sans, fontWeight = FontWeight(450), fontSize = 16.sp, lineHeight = 22.sp, lineHeightStyle = trim)
    val strong = ui.copy(fontWeight = FontWeight(650)); val button = TextStyle(fontFamily = Sans, fontWeight = FontWeight(650), fontSize = 17.sp, lineHeight = 22.sp)
    val code = TextStyle(fontFamily = Mono, fontWeight = FontWeight(400), fontSize = 14.sp, lineHeight = 21.sp)
    val num = TextStyle(fontFamily = Mono, fontWeight = FontWeight(600), fontSize = 14.sp, lineHeight = 18.sp)
}
