package dev.darkfiber.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.darkfiber.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lessons, papers, cases, outages and interviews are all read here. A lit fibre runs down the margin as far as you have
 * committed to an answer. What comes after an open question is not on the screen at all.
 */
@Composable fun ReadScreen(a: AppState, id: String) { val d = a.lib.docOf[id]; if (d == null) { Column(Modifier.statusBarsPadding().padding(EDGE)) { H("This page does not exist"); Link("Go back") { a.nav.back() } }; return }
    a.tick; val k = LocalInk.current; val free = d.kind == "guide" || d.kind == "project"; val shown = if (free) d.blocks.size else remember(a.tick, id) { val i = d.blocks.indexOfFirst { it is Gate && it.id !in a.me.answers }; if (i < 0) d.blocks.size else i + 1 }; val open = !free && (shown < d.blocks.size || d.blocks.lastOrNull().let { it is Gate && it.id !in a.me.answers })
    val st = rememberLazyListState(); val scope = rememberCoroutineScope(); val rail = Modifier
    Box(Modifier.fillMaxSize()) { LazyColumn(Modifier.fillMaxSize().imePadding(), st, horizontalAlignment = Alignment.CenterHorizontally) {
        item(key = "top") { Opener(a, d) }
        items(shown, key = { it }) { i -> val b = d.blocks[i]; Railed(k, lit = b !is Gate || b.id in a.me.answers, bead = b is Gate, first = i == 0) { BlockView(a, d, b) } }
        item(key = "end") { if (!open) End(a, d) else Box(Modifier.height(72.dp).navigationBarsPadding()) }
    }; BarStrip(strand(d.strand).color)
        // A question often ends exactly at the edge of the screen. Without this, nothing says that its answers are below.
        val below by remember(shown, open) { derivedStateOf { val v = st.layoutInfo.visibleItemsInfo; val g = v.firstOrNull { it.index == shown }; if (!open || v.isEmpty()) 0 else if (g == null) (if (v.last().index < shown) 1 else 0) else if (g.offset + g.size > st.layoutInfo.viewportEndOffset + 24 && g.offset > st.layoutInfo.viewportEndOffset * .3f) 2 else 0 } }
        if (below > 0) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(k.ground).tap { scope.launch { st.animateScrollToItem(shown, -(st.layoutInfo.viewportEndOffset * .12f).toInt()) } }.navigationBarsPadding()) { Row(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 15.dp), Arrangement.SpaceBetween) { T(if (below == 1) "A question is waiting" else "Choose your answer", Type.button, k.onGround); T("↓", Type.button, k.onGround) } }
    } }

@Composable private fun Railed(k: Ink, lit: Boolean, bead: Boolean, first: Boolean, c: @Composable () -> Unit) = Box(Modifier.fillMaxWidth(), Alignment.TopCenter) { Box(Modifier.widthIn(max = 680.dp).fillMaxWidth().drawBehind { val x = 9.dp.toPx(); val y = 34.dp.toPx(); val w = 3.dp.toPx(); if (lit) drawRect(k.accent, Offset(x - w / 2, 0f), Size(w, size.height)) else { drawRect(k.accent, Offset(x - w / 2, 0f), Size(w, y)); drawRect(k.hair, Offset(x - w / 2, y), Size(w, size.height - y)) }
        if (bead) { drawCircle(k.paper, 7.dp.toPx(), Offset(x, y)); if (lit) drawCircle(k.accent, 6.dp.toPx(), Offset(x, y)) else drawCircle(k.accent, 5.5.dp.toPx(), Offset(x, y), style = Stroke(2.5.dp.toPx())) } }.padding(start = 26.dp, end = EDGE)) { c() } }

private val KIND = mapOf("lesson" to "Lesson", "paper" to "Paper", "case" to "Case", "incident" to "Outage", "interview" to "Interview", "guide" to "Working in Covise", "project" to "Project")
@Composable private fun Opener(a: AppState, d: Doc) { val s = strand(d.strand); val src = d.meta["source"]?.let { a.lib.sources[it] }
    Column(Modifier.fillMaxWidth().background(s.color).statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) { Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(start = EDGE, end = EDGE, bottom = 26.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Link("Back", color = s.ink) { a.nav.back() }; T("${if (d.kind == "lesson") s.name else KIND[d.kind]}, ${d.minutes} min", Type.small, s.ink.copy(alpha = .85f)) }
        H(d.title, Type.poster.copy(fontSize = 46.sp, lineHeight = 46.sp), s.ink, Modifier.padding(top = 26.dp)); if (src != null) T("${src.authors.trimEnd('.')}. ${src.venue}, ${src.year}", Type.small, s.ink.copy(alpha = .85f), Modifier.padding(top = 10.dp))
        d.meta["goal"]?.let { T(it, Type.body.copy(fontSize = 18.5.sp), s.ink, Modifier.padding(top = 14.dp)) } } } }

@Composable fun BlockView(a: AppState, d: Doc, b: Block) { val k = LocalInk.current; val v = Modifier.padding(vertical = 9.dp)
    when (b) {
        is Para -> SelectionContainer { Rich(b.text, v) }
        is Head -> H(b.text, Type.h2, modifier = Modifier.padding(top = 30.dp, bottom = 6.dp))
        is Bullets -> Column(v) { b.items.forEachIndexed { i, t -> Row(Modifier.padding(vertical = 4.dp)) { if (b.ordered) T("${i + 1}", Type.num.copy(fontSize = 15.sp, lineHeight = 27.sp), k.accent, Modifier.width(24.dp)) else Box(Modifier.width(20.dp).padding(top = 11.dp)) { Box(Modifier.size(7.dp).background(k.accent)) }; Rich(t) } } }
        is Note -> NoteView(b); is Formula -> Box(Modifier.padding(vertical = 14.dp).fillMaxWidth().horizontalScroll(rememberScrollState())) { T(b.text, Type.code.copy(fontSize = 16.sp, lineHeight = 26.sp)) }
        is Code -> if (b.lang == "run") Runnable(b.code) else CodeText(b.code, b.lang, v)
        is Table -> TableView(b, v); is Seq -> Bleed { SeqFig(b) }; is Arch -> Bleed { ArchFig(b) }; is SimRef -> Bleed { SimFrame(b.name, b.args) }
        is TaskRef -> a.lib.taskOf[b.task]?.let { t -> Jump("Write it", t.title, t.id in a.me.passed) { a.nav.go(Route.Task(t.id)) } }; is MissionRef -> a.lib.missionOf[b.mission]?.let { t -> Jump("Run it", t.title, t.id in a.me.passed) { a.nav.go(Route.Mission(t.id)) } }
        is CanvasRef -> Jump("On the canvas", b.title, false) { a.canvas(Start(b.id, b.name, b.design, b.title, b.steps, b.run, b.send)) }; is Drawn -> DrawnView(a, b)
        is Ask -> AskView(b, a.me.answers[b.id]) { ans, score -> a.log("gate", b.id, "$score", "${b.concept ?: d.meta["teaches"].orEmpty()}|$ans") }
        is Num -> NumView(b, a.me.answers[b.id]) { ans, score -> a.log("gate", b.id, "$score", "${b.concept ?: (if (d.kind == "interview") "estimation" else d.meta["teaches"].orEmpty())}|$ans") }
        is Write -> WriteView(a, b, a.me.answers[b.id]) { ans, score -> a.log("gate", b.id, "$score", "${d.meta["teaches"].orEmpty()}|$ans") }
        is Investigate -> InvestigateView(b, a.me.answers[b.id]) { ans, score -> a.log("gate", b.id, "$score", "${d.meta["teaches"].orEmpty()}|$ans|op") }
        is Clarify -> ClarifyView(b, a.me.answers[b.id]) { ans, score -> a.log("gate", b.id, "$score", "${d.meta["teaches"].orEmpty()}|$ans") }
    } }
@Composable private fun Bleed(c: @Composable () -> Unit) = Box(Modifier.padding(vertical = 12.dp).fillMaxWidth()) { c() }
@Composable private fun Jump(verb: String, title: String, done: Boolean, go: () -> Unit) { val k = LocalInk.current; Row(Modifier.padding(vertical = 14.dp).fillMaxWidth().tap(onClick = go).background(k.ground).padding(18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(if (done) "$verb again" else verb, Type.small, k.onGround.copy(alpha = .85f)); T(title, Type.h3, k.onGround) }; if (done) Mark(true, k.onGround) } }

private val NOTES = mapOf("principle" to "Established", "heuristic" to "Rule of thumb", "debate" to "Engineers disagree", "covise" to "In Covise", "warning" to "Watch out", "desk" to "At your desk, in Covise", "idea" to "The idea", "assumption" to "Assumes", "today" to "Today", "limit" to "Limits")
@Composable private fun NoteView(n: Note) { val k = LocalInk.current; val cov = n.kind == "covise" || n.kind == "desk"; val c = if (cov) inkFor(strand(3), k.dark).accent else k.accent
    Column(Modifier.padding(vertical = 14.dp).fillMaxWidth().drawBehind { drawRect(c, size = Size(4.dp.toPx(), size.height)) }.padding(start = 16.dp)) { T(NOTES[n.kind] ?: n.kind, Type.strong, c); for (t in n.text) Rich(t, Modifier.padding(top = 4.dp), Type.body.copy(fontSize = 16.5.sp, lineHeight = 25.sp)) } }
@Composable private fun TableView(t: Table, m: Modifier) { val k = LocalInk.current; val n = t.rows[0].size; Column(m.fillMaxWidth().then(if (n > 3) Modifier.horizontalScroll(rememberScrollState()) else Modifier)) { t.rows.forEachIndexed { i, r -> Row(if (n > 3) Modifier.width((n * 118).dp).padding(vertical = 9.dp) else Modifier.fillMaxWidth().padding(vertical = 9.dp)) { r.forEachIndexed { j, c -> Box(Modifier.weight(if (j == 0) .9f else 1.1f).padding(end = 10.dp)) { Rich(c, style = if (i == 0) Type.small.copy(fontWeight = Type.strong.fontWeight) else Type.small.copy(fontSize = 15.sp, lineHeight = 21.sp), color = if (i == 0) k.soft else k.ink) } } }; Hair(color = if (i == 0) k.ink else k.hair) } } }

@Composable private fun End(a: AppState, d: Doc) { val k = LocalInk.current; if (d.kind == "guide" || d.kind == "project") { val l = if (d.kind == "guide") a.lib.guides else a.lib.projects; val nx = l.getOrNull(l.indexOf(d) + 1); Column(Modifier.fillMaxWidth().padding(top = 34.dp).background(k.ground).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) { Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = EDGE, vertical = 28.dp)) { if (nx != null) { T("Next", Type.small, k.onGround); H(nx.title, Type.title, k.onGround, Modifier.padding(bottom = 16.dp)); Block("Open", fill = k.onGround, color = k.ground, note = "${nx.minutes} min") { a.nav.swap(Route.Read(nx.id)) } } else H("Now draw something of your own", Type.title, k.onGround, Modifier.padding(bottom = 16.dp)); Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(24.dp)) { Link("Open the canvas", color = k.onGround) { a.canvas() }; Link("All pages", color = k.onGround) { a.nav.home() } } } }; return }; val done = d.id in a.me.done; val asks = d.gates; val right = asks.count { g -> a.me.answers[g.id] != null && a.me.answers[g.id]!!.startsWith("+") }
    Column(Modifier.fillMaxWidth().padding(top = 34.dp).background(k.ground).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) { Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = EDGE, vertical = 28.dp)) {
        if (!done) { H(when (d.kind) { "lesson" -> "Light it"; "paper" -> "Shelve it as read"; else -> "Close the file" }, Type.title, k.onGround); T((if (asks.isNotEmpty()) "You got $right of ${asks.size} on the first try. " else "") + (if (d.cards.isNotEmpty()) "${d.cards.size} question${if (d.cards.size == 1) "" else "s"} will come back over the next weeks, each just before you would forget it." else ""), Type.body, k.onGround, Modifier.padding(top = 10.dp, bottom = 18.dp)); Block("Done", fill = k.onGround, color = k.ground) { a.log("done", d.id) } }
        else { val nx = a.me.nextLessons().firstOrNull(); H(if (d.kind == "lesson") "Lit" else "Done", Type.title, k.onGround)
            if (nx != null) { T("Next: ${nx.title}. ${a.me.unlocks(nx.id).let { if (it > 1) "$it later lessons build on it." else nx.meta["goal"].orEmpty() }}", Type.body, k.onGround, Modifier.padding(top = 10.dp, bottom = 18.dp)); Block(nx.title, fill = k.onGround, color = k.ground, note = "${nx.minutes} min") { a.nav.swap(Route.Read(nx.id)) } } else T("There is nothing left in the cable you have not lit.", Type.body, k.onGround, Modifier.padding(vertical = 10.dp))
            Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(24.dp)) { Link("Go to Today", color = k.onGround) { a.nav.tab(Route.Now) }; if (asks.isNotEmpty()) Link("Answer again", color = k.onGround) { a.log("ungate", d.id) } } } } } }

// ---------------------------------------------------------------- questions
@Composable fun AskView(q: Ask, given: String?, onAnswer: (String, Double) -> Unit) { val k = LocalInk.current; var pick by rememberSaveable(q.id) { mutableStateOf("") }; val shut = given != null; val sel = (if (shut) given!!.drop(1) else pick).split(',').mapNotNull { it.toIntOrNull() }.toSet(); val tick = rememberTick()
    Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp).animateContentSize()) { T(rich(q.q, k, LocalApp.current, head = true), Type.q); if (q.multi && !shut) Small("Choose every one that is right.", Modifier.padding(top = 6.dp)); Spacer(Modifier.height(8.dp))
        remember(q.id) { order(q) }.forEach { i -> val o = q.options[i]; val on = i in sel; val c = if (!shut) k.ink else if (o.right) k.good else if (on) k.bad else k.soft
            Column(Modifier.fillMaxWidth().then(if (shut) Modifier else Modifier.tap(null, if (q.multi) Role.Checkbox else Role.RadioButton) { tick(); pick = (if (q.multi) (if (on) sel - i else sel + i) else setOf(i)).joinToString(",") }).semantics { selected = on }.background(if (on && !shut) k.wash else Color.Transparent)) { Row(Modifier.padding(vertical = 13.dp)) {
                Box(Modifier.padding(top = 3.dp, end = 13.dp, start = 4.dp).size(16.dp).drawBehind { val w = 2.dp.toPx(); if (shut && o.right) drawRect(c) else if (shut && on) { drawLine(c, Offset.Zero, Offset(size.width, size.height), w * 1.4f); drawLine(c, Offset(size.width, 0f), Offset(0f, size.height), w * 1.4f) } else { drawRect(c, style = Stroke(w), topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w)); if (on) drawRect(c, Offset(size.width * .27f, size.height * .27f), Size(size.width * .46f, size.height * .46f)) } })
                Column { T(rich(o.text, k, LocalApp.current, c), if (shut && (o.right || on)) Type.strong else Type.ui, c); if (shut) Rich(o.why, Modifier.padding(top = 5.dp), Type.body.copy(fontSize = 16.sp, lineHeight = 24.sp), if (o.right || on) k.ink else k.soft) } }; Hair() } }
        if (!shut) Block("Commit", Modifier.padding(top = 14.dp), enabled = sel.isNotEmpty()) { val right = q.options.indices.filter { q.options[it].right }.toSet(); val sc = if (sel == right) 1.0 else if (q.multi) (sel.intersect(right).size - (sel - right).size).coerceAtLeast(0).toDouble() / right.size * .8 else 0.0; onAnswer((if (sel == right) "+" else "-") + sel.joinToString(","), sc) } } }

@Composable fun Field(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, hint: String = "", number: Boolean = false, lines: Int = 1, onDone: () -> Unit = {}) { val k = LocalInk.current
    BasicTextField(value, onChange, modifier.fillMaxWidth().background(k.wash).padding(horizontal = 14.dp, vertical = 14.dp), textStyle = (if (number) Type.num.copy(fontSize = 20.sp, lineHeight = 26.sp) else Type.ui).copy(color = k.ink), cursorBrush = SolidColor(k.accent), singleLine = lines == 1, minLines = lines, keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text, imeAction = if (lines == 1) ImeAction.Done else ImeAction.Default), keyboardActions = KeyboardActions(onDone = { onDone() }), decorationBox = { f -> if (value.isEmpty()) T(hint, Type.ui, k.soft); f() }) }

/** Accepts 1500, 1.5k, 2M, 3e9, 40%. */
fun readNumber(s: String): Double? { val t = s.trim().replace(",", "").replace(" ", "").replace("_", ""); if (t.isEmpty()) return null; val m = mapOf('k' to 1e3, 'K' to 1e3, 'm' to 1e6, 'M' to 1e6, 'b' to 1e9, 'B' to 1e9, 'g' to 1e9, 'G' to 1e9, 't' to 1e12, 'T' to 1e12, 'P' to 1e15, '%' to 1.0); return m[t.last()]?.let { f -> t.dropLast(1).toDoubleOrNull()?.times(f) } ?: t.toDoubleOrNull() }
fun near(got: Double, want: Double, tol: Double) = kotlin.math.abs(got - want) <= kotlin.math.abs(want) * tol + 1e-9

/** A number to choose. [typed] asks for your own instead, for practice in estimating; either way you can change to the other. */
@Composable fun NumView(q: Num, given: String?, typed: Boolean = false, onAnswer: (String, Double) -> Unit) { val k = LocalInk.current; var t by rememberSaveable(q.id) { mutableStateOf("") }; var own by rememberSaveable(q.id) { mutableStateOf(typed) }; var pick by rememberSaveable(q.id) { mutableIntStateOf(-1) }; val opts = remember(q.id, q.q) { choices(q) }; val tick = rememberTick(); val v = if (own) readNumber(t) else opts.getOrNull(pick)
    fun go() { if (v != null) { val ok = near(v, q.answer, q.tol); onAnswer((if (ok) "+" else "-") + (if (own) t.trim() else human(v)), if (ok) 1.0 else if (own && v > 0 && q.answer > 0 && kotlin.math.abs(kotlin.math.log10(v / q.answer)) < .5) .4 else 0.0) } }
    Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp).animateContentSize()) { T(rich(q.q, k, LocalApp.current, head = true), Type.q)
        if (given == null) { if (own) { Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) { Field(t, { t = it }, Modifier.weight(1f), "Your number", true) { go() }; if (q.unit.isNotEmpty()) T(q.unit, Type.strong, modifier = Modifier.padding(start = 12.dp)) }; Small("Within ${(q.tol * 100).toInt()}% counts. 20k, 3M and 1.5e9 all work.", Modifier.padding(top = 6.dp, bottom = 12.dp)) }
            else { Spacer(Modifier.height(8.dp)); opts.forEachIndexed { i, o -> val on = i == pick; Column(Modifier.fillMaxWidth().tap(null, Role.RadioButton) { tick(); pick = i }.semantics { selected = on }.background(if (on) k.wash else Color.Transparent)) { Row(Modifier.padding(vertical = 13.dp)) { Tick(on, k.ink); T("${human(o)} ${q.unit}".trim(), Type.ui) }; Hair() } }; Spacer(Modifier.height(14.dp)) }
            Block("Commit", enabled = v != null) { go() }; Link(if (own) "Choose from four numbers" else "Type my own number") { own = !own } }
        else { val ok = given.startsWith("+"); T("${if (ok) "Right" else "Not quite"}. You said ${given.drop(1)}, the answer is ${human(q.answer)} ${q.unit}.", Type.strong, if (ok) k.good else k.bad, Modifier.padding(top = 10.dp)); Rich(q.why, Modifier.padding(top = 6.dp), Type.body.copy(fontSize = 16.5.sp, lineHeight = 25.sp)) } } }
@Composable private fun Tick(on: Boolean, c: Color) = Box(Modifier.padding(top = 3.dp, end = 13.dp, start = 4.dp).size(16.dp).drawBehind { val w = 2.dp.toPx(); drawRect(c, style = Stroke(w), topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w)); if (on) drawRect(c, Offset(size.width * .27f, size.height * .27f), Size(size.width * .46f, size.height * .46f)) })

/** You answer in your own words, then check yourself against what a strong answer contains. Nothing here pretends to grade prose. */
@Composable fun WriteView(a: AppState, q: Write, given: String?, onAnswer: (String, Double) -> Unit) { val k = LocalInk.current; var t by rememberSaveable(q.id) { mutableStateOf(a.store.text("write-${q.id}").orEmpty()) }; var shown by rememberSaveable(q.id) { mutableStateOf(false) }; var got by rememberSaveable(q.id) { mutableStateOf("") }; val shut = given != null; val sel = (if (shut) given!!.drop(1) else got).split(',').mapNotNull { it.toIntOrNull() }.toSet()
    Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp).animateContentSize()) { T(rich(q.prompt, k, LocalApp.current, head = true), Type.q); Spacer(Modifier.height(12.dp))
        if (shown || shut) { if (t.isNotBlank()) Rich("“${t.trim()}”", Modifier.padding(bottom = 12.dp), Type.body.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, fontSize = 16.sp, lineHeight = 24.sp)); T(if (shut) "A strong answer covers" else "A strong answer covers these. Tick what yours really said.", Type.strong) } else Field(t, { t = it; a.store.text("write-${q.id}", it) }, hint = "Answer as you would out loud. A few sentences.", lines = 5)
        if (shown || shut) q.points.forEachIndexed { i, p -> val on = i in sel; Row(Modifier.fillMaxWidth().then(if (shut) Modifier else Modifier.tap(null, Role.Checkbox) { got = (if (on) sel - i else sel + i).joinToString(",") }).semantics { selected = on }.padding(vertical = 10.dp)) { Box(Modifier.padding(top = 3.dp, end = 13.dp).size(16.dp).drawBehind { if (on) drawRect(k.good) else drawRect(k.soft, style = Stroke(2.dp.toPx())) }); Rich(p, style = Type.body.copy(fontSize = 16.sp, lineHeight = 24.sp)) }; Hair() }
        if (!shut) Block(if (!shown) "Compare" else "Record it", Modifier.padding(top = 14.dp), enabled = shown || t.trim().length >= 25, note = if (!shown && t.trim().length < 25) "Write it first" else null) { if (!shown) shown = true else onAnswer((if (sel.size * 3 >= q.points.size * 2) "+" else "-") + sel.joinToString(","), sel.size.toDouble() / q.points.size) }; if (!shut && !shown) Link("I have it in my head. Show the points") { shown = true } } }

@Composable fun InvestigateView(q: Investigate, given: String?, onAnswer: (String, Double) -> Unit) { val k = LocalInk.current; var open by rememberSaveable(q.id) { mutableStateOf("") }; val shut = given != null; val seen = (if (shut) given!!.drop(1) else open).split(',').mapNotNull { it.toIntOrNull() }; val cost = seen.sumOf { q.probes[it].cost }; val useful = q.probes.count { it.useful }
    Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp).animateContentSize()) { T(rich(q.prompt, k, LocalApp.current, head = true), Type.q); Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.SpaceBetween) { Small("Every look takes time. Start with the best one.", Modifier.weight(1f).padding(end = 12.dp)); T("$cost min gone", Type.num, if (cost > 25) k.bad else k.ink, max = 1) }; Hair(color = k.ink)
        q.probes.forEachIndexed { i, p -> val on = i in seen; Column(Modifier.fillMaxWidth().then(if (on || shut) Modifier else Modifier.tap { open = (seen + i).joinToString(",") }).padding(vertical = 12.dp)) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T(p.name, if (on) Type.strong else Type.ui, if (shut && !on) k.soft else k.ink, Modifier.weight(1f)); T("${p.cost} min", Type.num, k.soft, Modifier.padding(start = 12.dp)) }; if (on || shut && p.useful) Rich(p.finding, Modifier.padding(top = 6.dp), Type.body.copy(fontSize = 16.sp, lineHeight = 24.sp), if (on) k.ink else k.soft) }; Hair() }
        if (!shut) Block("I know enough", Modifier.padding(top = 14.dp), enabled = seen.isNotEmpty()) { val hit = seen.count { q.probes[it].useful }; val waste = seen.size - hit; onAnswer((if (hit * 3 >= useful * 2) "+" else "-") + seen.joinToString(","), (hit.toDouble() / useful - waste * .1).coerceIn(0.0, 1.0)) } else Small("You found ${seen.count { q.probes[it].useful }} of the $useful clues that matter, and spent $cost minutes of the outage.", Modifier.padding(top = 10.dp)) } }

@Composable fun ClarifyView(q: Clarify, given: String?, onAnswer: (String, Double) -> Unit) { val k = LocalInk.current; var open by rememberSaveable(q.id) { mutableStateOf("") }; val shut = given != null; val seen = (if (shut) given!!.drop(1) else open).split(',').mapNotNull { it.toIntOrNull() }; val left = q.budget - seen.size; val useful = q.probes.count { it.useful }.coerceAtMost(q.budget)
    Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp).animateContentSize()) { T(rich(q.prompt, k, LocalApp.current, head = true), Type.q); Small(if (shut) "The questions that change the design are marked." else "You have time for $left more question${if (left == 1) "" else "s"}.", Modifier.padding(vertical = 10.dp)); Hair(color = k.ink)
        q.probes.forEachIndexed { i, p -> val on = i in seen; Column(Modifier.fillMaxWidth().then(if (on || shut || left == 0) Modifier else Modifier.tap { open = (seen + i).joinToString(",") }).padding(vertical = 12.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { T(p.name, if (on) Type.strong else Type.ui, if (!on && (left == 0 || shut)) k.soft else k.ink, Modifier.weight(1f)); if (shut && p.useful) Mark(true) }; if (on || shut) Rich(p.finding, Modifier.padding(top = 6.dp), Type.body.copy(fontSize = 16.sp, lineHeight = 24.sp), if (on) k.ink else k.soft) }; Hair() }
        if (!shut) Block("Start designing", Modifier.padding(top = 14.dp), enabled = seen.isNotEmpty()) { val hit = seen.count { q.probes[it].useful }; onAnswer((if (hit * 3 >= useful * 2) "+" else "-") + seen.joinToString(","), hit.toDouble() / useful) } } }

// ---------------------------------------------------------------- code
@Composable fun CodeText(code: String, lang: String, modifier: Modifier = Modifier) { val k = LocalInk.current; SelectionContainer { Box(modifier.fillMaxWidth().background(k.wash).horizontalScroll(rememberScrollState()).padding(14.dp)) { T(remember(code, k) { paint(code, k, lang) }, Type.code) } } }
@Composable private fun Runnable(src: String) { val k = LocalInk.current; var code by rememberSaveable(src) { mutableStateOf(src) }; var out by remember { mutableStateOf<RunResult?>(null) }; val scope = rememberCoroutineScope(); var busy by remember { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 12.dp).fillMaxWidth().background(k.wash)) { Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(14.dp)) { BasicTextField(code, { code = it }, textStyle = Type.code.copy(color = k.ink), cursorBrush = SolidColor(k.accent), visualTransformation = { t -> androidx.compose.ui.text.input.TransformedText(paint(t.text, k, "python"), androidx.compose.ui.text.input.OffsetMapping.Identity) }, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii)) }
        Row(Modifier.padding(start = 14.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) { Act(if (busy) "Running" else "Run", enabled = !busy) { busy = true; scope.launch { out = withContext(Dispatchers.Default) { Py.run(code) }; busy = false } }; if (code != src) Act("Reset") { code = src; out = null } }
        out?.let { r -> Hair(); Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(14.dp)) { T(r.out.trimEnd() + (r.error?.let { (if (r.out.isBlank()) "" else "\n") + it + if (r.line > 0) " (line ${r.line})" else "" } ?: ""), Type.code, if (r.error != null) k.bad else k.ink) } } } }
