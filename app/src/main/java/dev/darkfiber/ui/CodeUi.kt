@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package dev.darkfiber.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.darkfiber.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val KW = setOf("def", "return", "if", "else", "elif", "for", "while", "in", "not", "and", "or", "class", "import", "from", "as", "try", "except", "finally", "raise", "lambda", "pass", "break", "continue", "None", "True", "False", "is", "nonlocal", "global", "assert", "del", "yield", "async", "await", "with", "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "BEGIN", "COMMIT", "ROLLBACK", "CREATE", "INDEX", "ON", "TABLE", "PRIMARY", "KEY", "ORDER", "BY", "LIMIT", "AND", "FOR", "SKIP", "LOCKED", "EXPLAIN", "ANALYZE", "CONFLICT", "DO", "NOTHING", "RETURNING", "JOIN", "DELETE")
private val TOK = Regex("""(#[^\n]*|--[^\n]*|//[^\n]*)|("{3}[\s\S]*?"{3}|"[^"\n]*"|'[^'\n]*')|(\b\d[\d_.a-fxA-F]*\b)|([A-Za-z_]\w*)""")
fun paint(s: String, k: Ink, lang: String): AnnotatedString = buildAnnotatedString { append(s); if (lang == "text") return@buildAnnotatedString
    for (m in TOK.findAll(s)) { val g = m.groups; val st = when { g[1] != null -> if (lang != "yaml" && g[1]!!.value.startsWith("//") && lang.startsWith("py")) null else if (g[1]!!.value.startsWith("--") && lang != "sql") null else SpanStyle(color = k.soft); g[2] != null -> SpanStyle(color = k.good); g[3] != null -> SpanStyle(color = k.accent); g[4] != null && g[4]!!.value in KW && lang != "yaml" && lang != "http" -> SpanStyle(fontWeight = FontWeight(600), color = k.accent); else -> null }; if (st != null) addStyle(st, m.range.first, m.range.last + 1) } }

/** Keeps the indentation going on a new line, and one level deeper after a colon. */
fun smart(old: TextFieldValue, new: TextFieldValue): TextFieldValue { if (new.text.length != old.text.length + 1 || !new.selection.collapsed) return new; val at = new.selection.start; if (at < 1 || new.text[at - 1] != '\n') return new; val line = new.text.substring(0, at - 1).substringAfterLast('\n'); var pad = line.takeWhile { it == ' ' }; if (line.trimEnd().endsWith(":")) pad += "    " else if (line.trim().substringBefore(' ') in setOf("return", "pass", "break", "continue", "raise")) pad = pad.dropLast(4); return new.copy(text = new.text.substring(0, at) + pad + new.text.substring(at), selection = TextRange(at + pad.length)) }
private fun put(v: TextFieldValue, s: String): TextFieldValue { val a = v.selection.min; val b = v.selection.max; val pair = mapOf("(" to ")", "[" to "]", "{" to "}")[s].orEmpty(); return TextFieldValue(v.text.substring(0, a) + s + v.text.substring(a, b) + pair + v.text.substring(b), TextRange(a + s.length + (b - a))) }
private fun dedent(v: TextFieldValue): TextFieldValue { val st = v.text.lastIndexOf('\n', v.selection.min - 1) + 1; val n = v.text.substring(st).takeWhile { it == ' ' }.length.coerceAtMost(4); return if (n == 0) v else TextFieldValue(v.text.removeRange(st, st + n), TextRange((v.selection.min - n).coerceAtLeast(st))) }

@Composable fun Editor(v: TextFieldValue, onChange: (TextFieldValue) -> Unit, modifier: Modifier = Modifier, errorLine: Int = 0) { val k = LocalInk.current; val n = v.text.count { it == '\n' } + 1
    Row(modifier.fillMaxWidth().background(k.wash)) { T((1..n).joinToString("\n"), Type.code.copy(textAlign = androidx.compose.ui.text.style.TextAlign.End), k.soft, Modifier.width(40.dp).padding(top = 14.dp, end = 10.dp, bottom = 14.dp), align = androidx.compose.ui.text.style.TextAlign.End)
        Box(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(vertical = 14.dp).padding(end = 60.dp)) { BasicTextField(v, { onChange(smart(v, it)) }, Modifier.widthIn(min = 300.dp).defaultMinSize(minHeight = 180.dp), textStyle = Type.code.copy(color = k.ink), cursorBrush = SolidColor(k.accent), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
            visualTransformation = { t -> TransformedText(buildAnnotatedString { append(paint(t.text, k, "python")); if (errorLine > 0) { var a = 0; repeat(errorLine - 1) { a = t.text.indexOf('\n', a) + 1 }; val b = t.text.indexOf('\n', a).let { if (it < 0) t.text.length else it }; if (a in 0..b) addStyle(SpanStyle(background = k.bad.copy(alpha = .25f)), a, b) } }, OffsetMapping.Identity) }) } } }
@Composable private fun Keys(v: TextFieldValue, onChange: (TextFieldValue) -> Unit) { val k = LocalInk.current; Row(Modifier.fillMaxWidth().background(k.paper).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp)) { Key("⇥", "Indent") { onChange(put(v, "    ")) }; Key("⇤", "Remove indent") { onChange(dedent(v)) }; for (s in listOf("(", "[", "{", ":", "=", "_", "\"", ".", ",", "+", "-", "*", "/", "%", "<", ">", "!", "#")) Key(s, s) { onChange(put(v, s)) } } }
@Composable private fun Key(s: String, label: String, f: () -> Unit) = Box(Modifier.size(42.dp, 46.dp).tap(label, onClick = f), Alignment.Center) { T(s, Type.num.copy(fontSize = 18.sp)) }
@Composable fun Output(r: RunResult) { val k = LocalInk.current; if (r.out.isNotBlank()) Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp)) { T(r.out.trimEnd(), Type.code) }; if (r.error != null) T(r.error + if (r.line > 0) "\nline ${r.line}" else "", Type.code, k.bad, Modifier.padding(vertical = 10.dp)) }

@Composable fun TaskScreen(a: AppState, id: String) { val t = a.lib.taskOf[id] ?: return; val k = LocalInk.current; val key = "task-$id"; var v by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(a.store.text(key) ?: t.starter)) }; var res by remember { mutableStateOf<RunResult?>(null) }; var busy by remember { mutableStateOf(false) }; var hints by rememberSaveableInt(0); var sol by rememberSaveable { mutableStateOf(false) }; val scope = rememberCoroutineScope(); val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current; val s = strand(t.strand); a.tick
    fun set(n: TextFieldValue) { if (n.text != v.text) a.store.text(key, n.text); v = n }
    fun run() { busy = true; kb?.hide(); scope.launch { val r = withContext(Dispatchers.Default) { Py.run(v.text, t.tests) }; res = r; busy = false; if (r.passed) a.log("pass", id, if (sol) "0.4" else if (hints > 0) "0.8" else "1.0") else a.log("try", id, "0") } }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().imePadding()) { Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().background(s.color).statusBarsPadding().padding(start = EDGE, end = EDGE, bottom = 20.dp)) { TopRow(a, "Back", s.ink); H(t.title, Type.title, s.ink, Modifier.padding(top = 14.dp)); if (id in a.me.passed) T("You have passed this one.", Type.small, s.ink, Modifier.padding(top = 8.dp)) }
        Column(Modifier.padding(horizontal = EDGE, vertical = 12.dp)) { for (p in t.brief.split(Regex("\n\\s*\n"))) if (p.trimStart().startsWith("    ") || p.startsWith("    ")) CodeText(p.trimIndent(), "python", Modifier.padding(vertical = 8.dp)) else Rich(p.replace('\n', ' '), Modifier.padding(vertical = 7.dp)) }
        Editor(v, ::set, errorLine = res?.line ?: 0)
        Column(Modifier.padding(horizontal = EDGE)) { res?.let { r -> val ok = r.checks.count { it.ok }; if (r.checks.isNotEmpty()) { H(if (r.passed) "All ${r.checks.size} checks pass" else "$ok of ${r.checks.size} checks pass", Type.h2, if (r.passed) k.good else k.ink, Modifier.padding(top = 18.dp, bottom = 8.dp)); Hair(color = k.ink) }
            Output(r); for (c in r.checks) { Column(Modifier.padding(vertical = 9.dp)) { T((if (c.ok) "✓ " else "✕ ") + c.name, Type.strong, if (c.ok) k.good else k.bad); if (!c.ok) { T("got   ${c.got}\nwant  ${c.want}", Type.code, modifier = Modifier.padding(top = 4.dp)) } }; Hair() }; if (r.passed) { Rich("Compare yours with the reference solution. A different shape that passes is still right; look for the case it handles that yours handles by luck.", Modifier.padding(top = 14.dp)); if (!sol) Link("Show the reference") { sol = true } } }
            for (i in 0 until hints) Rich("**Hint ${i + 1}.** ${t.hints[i]}", Modifier.padding(top = 12.dp)); if (sol) { H("Reference", Type.h3, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)); CodeText(t.solution, "python") }
            Row(Modifier.padding(top = 8.dp, bottom = 30.dp), Arrangement.spacedBy(24.dp)) { if (hints < t.hints.size) Link("Hint") { hints++ } else if (!sol) Link("Show the solution") { sol = true }; Link("Start over") { set(TextFieldValue(t.starter)); res = null } } } }
        Keys(v, ::set); Block(if (busy) "Running" else "Run the checks", enabled = !busy) { run() }; if (!WindowInsets.isImeVisible) Spacer(Modifier.navigationBarsPadding()) }; BarStrip(s.color) } }

@Composable fun PadScreen(a: AppState) { val k = LocalInk.current; var v by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(a.store.text("pad") ?: "# Scratch space. The standard library here is small:\n# math, random, heapq, bisect, collections, itertools, functools.\n\nservers = 100\np_slow = 0.01\nprint(f\"{1 - (1 - p_slow) ** servers:.0%} of requests that touch all {servers} servers are slow\")\n")) }; var res by remember { mutableStateOf<RunResult?>(null) }; var busy by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope(); fun set(n: TextFieldValue) { if (n.text != v.text) a.store.text("pad", n.text); v = n }
    BarIcons(k.paper); Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) { Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Box(Modifier.padding(horizontal = EDGE)) { TopRow(a, "Back", k.ink) }; Editor(v, ::set, errorLine = res?.line ?: 0); Column(Modifier.padding(EDGE)) { res?.let { Output(it); Small("%,d steps".format(it.steps)) } } }; Keys(v, ::set); Block(if (busy) "Running" else "Run", enabled = !busy) { busy = true; scope.launch { res = withContext(Dispatchers.Default) { Py.run(v.text) }; busy = false } }; if (!WindowInsets.isImeVisible) Spacer(Modifier.navigationBarsPadding()) } }
