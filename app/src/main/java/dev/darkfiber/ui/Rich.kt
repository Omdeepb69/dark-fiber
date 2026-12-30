package dev.darkfiber.ui

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em

private val MARK = Regex("""\*\*(.+?)\*\*|(?<![*\w])\*(?=\S)(.+?)\*|`([^`]+)`|\[([^\]]+)]\(([^)]+)\)|\{(\w+)\}""")
/** **bold**, *italic*, `code`, [a term](concept-id) that explains itself when tapped, and {source} citations. */
fun rich(s: String, k: Ink, a: AppState?, color: Color = k.ink, head: Boolean = false): AnnotatedString = buildAnnotatedString { var at = 0
    for (m in MARK.findAll(s)) { append(s.substring(at, m.range.first)); at = m.range.last + 1; val g = m.groupValues
        when { g[1].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight(700))) { append(rich(g[1], k, a, color)) }; g[2].isNotEmpty() -> withStyle(if (head) SpanStyle(color = k.accent) else SpanStyle(fontStyle = FontStyle.Italic)) { append(g[2]) }; g[3].isNotEmpty() -> withStyle(SpanStyle(fontFamily = Mono, fontSize = .9.em, background = color.copy(alpha = .07f))) { append(g[3]) }
            g[4].isNotEmpty() -> { val t = g[5]; withLink(LinkAnnotation.Clickable(t, TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline, color = if (color == k.ink) k.accent else color))) { a?.let { x -> when { t.startsWith("block:") -> x.nav.go(Route.Node(t.drop(6))); t.startsWith("join:") -> x.nav.go(Route.Joined(t.drop(5).substringBefore('>'), t.substringAfter('>'))); t.startsWith("doc:") -> x.nav.go(Route.Read(t.drop(4))); t.startsWith("sim:") -> x.nav.go(Route.Sim(t.drop(4))); t.startsWith("mission:") -> x.nav.go(Route.Mission(t.drop(8))); t.startsWith("task:") -> x.nav.go(Route.Task(t.drop(5))); else -> x.sheet = Peek.OfConcept(t) } } }) { append(g[4]) } }
            a?.lib?.sources?.containsKey(g[6]) != true -> append(m.value)
            else -> { val src = a.lib.sources[g[6]]; withLink(LinkAnnotation.Clickable(g[6], TextLinkStyles(SpanStyle(color = if (color == k.ink) k.soft else color, fontFamily = Sans, fontSize = .74.em, textDecoration = TextDecoration.Underline))) { a.sheet = Peek.OfSource(g[6]) }) { append(src?.let { "${it.authors.substringBefore(',').substringBefore(" et al").split(' ').last()} ${it.year}" } ?: g[6]) } } } }
    append(s.substring(at)) }
/** The same text without its marks, for one-line summaries. */
fun plain(s: String) = MARK.replace(s) { m -> m.groupValues.let { g -> if (g[6].isNotEmpty()) "" else g[1] + g[2] + g[3] + g[4] } }.trim()
@Composable fun Rich(s: String, modifier: Modifier = Modifier, style: TextStyle = Type.body, color: Color = LocalInk.current.ink) { val k = LocalInk.current; val a = LocalApp.current; T(remember(s, k, color) { rich(s, k, a, color) }, style, color, modifier) }
