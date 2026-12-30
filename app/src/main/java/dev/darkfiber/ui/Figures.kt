package dev.darkfiber.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import dev.darkfiber.core.*

/** Colour by what a block is for; the same families as Covise's palette, from the strands. */
fun kindColor(type: String): Color = when (type) { "gateway", "cdn" -> strand(12).color; "db", "search" -> Color(0xFFB4602F); "cache", "mem" -> strand(7).color; "queue", "log" -> strand(9).color; "disk" -> Color(0xFF0E8E54); "gpu" -> strand(10).color; "nginx" -> strand(12).color; "fastapi-service", "saga", "read-model", "websocket-service", "nextjs" -> Color(0xFF2F62E0); "worker" -> Color(0xFF7D4BD0); "postgres", "mysql", "mongodb", "elasticsearch", "cassandra", "qdrant", "postgres-replica", "pgbouncer" -> Color(0xFFB4602F); "redis" -> strand(7).color; "rabbitmq", "kafka", "nats" -> strand(9).color; "object-storage" -> Color(0xFF0E8E54); "external-api" -> strand(11).color; else -> strand(5).color }
fun kindInk(type: String): Color = kindColor(type).let { if (it.luminance() > .3f) Color(0xFF0B0B0C) else Color.White }

/** Plain line glyphs, drawn in a unit square. */
fun DrawScope.glyph(kind: String, o: Offset, s: Float, c: Color) { val type = when (kind) { "gateway" -> "nginx"; "db" -> "postgres"; "cache" -> "redis"; "queue" -> "rabbitmq"; "log" -> "kafka"; else -> kind }; val w = Stroke(s * .09f, cap = StrokeCap.Square); fun p(x: Float, y: Float) = o + Offset(x * s, y * s)
    fun l(a: Float, b: Float, x: Float, y: Float) = drawLine(c, p(a, b), p(x, y), s * .09f)
    when (type) {
        "client" -> { drawRect(c, p(.28f, .08f), Size(s * .44f, s * .84f), style = w); l(.44f, .78f, .56f, .78f) }
        "nginx" -> { l(.08f, .5f, .4f, .5f); l(.4f, .5f, .9f, .15f); l(.4f, .5f, .9f, .5f); l(.4f, .5f, .9f, .85f) }
        "worker" -> { for (i in 0..2) { val a = Math.PI / 3 * i; val x = Math.cos(a).toFloat() * .4f; val y = Math.sin(a).toFloat() * .4f; l(.5f - x, .5f - y, .5f + x, .5f + y) }; drawCircle(c, s * .2f, p(.5f, .5f), style = w) }
        "redis" -> { val z = Path().apply { moveTo(p(.58f, .05f).x, p(.58f, .05f).y); lineTo(p(.22f, .55f).x, p(.22f, .55f).y); lineTo(p(.48f, .55f).x, p(.48f, .55f).y); lineTo(p(.4f, .95f).x, p(.4f, .95f).y); lineTo(p(.8f, .4f).x, p(.8f, .4f).y); lineTo(p(.52f, .4f).x, p(.52f, .4f).y); close() }; drawPath(z, c) }
        "rabbitmq", "nats" -> { for (i in 0..2) drawRect(c, p(.06f + i * .32f, .3f), Size(s * .22f, s * .4f), style = if (i == 0) Fill else w) }
        "kafka" -> { for (i in 0..2) { l(.08f, .22f + i * .28f, .92f, .22f + i * .28f); l(.3f + i * .16f, .12f + i * .28f, .3f + i * .16f, .32f + i * .28f) } }
        "postgres", "mysql", "mongodb", "elasticsearch", "cassandra", "qdrant", "postgres-replica" -> { drawOval(c, p(.14f, .06f), Size(s * .72f, s * .28f), style = w); l(.14f, .2f, .14f, .8f); l(.86f, .2f, .86f, .8f); drawArc(c, 0f, 180f, false, p(.14f, .66f), Size(s * .72f, s * .28f), style = w); if (type == "postgres-replica") drawArc(c, 0f, 180f, false, p(.14f, .36f), Size(s * .72f, s * .28f), style = w) }
        "pgbouncer" -> { l(.05f, .15f, .4f, .5f); l(.05f, .5f, .4f, .5f); l(.05f, .85f, .4f, .5f); l(.4f, .5f, .95f, .5f) }
        "object-storage" -> { l(.1f, .15f, .9f, .15f); l(.1f, .15f, .24f, .9f); l(.9f, .15f, .76f, .9f); l(.24f, .9f, .76f, .9f) }
        "external-api" -> { drawCircle(c, s * .42f, p(.5f, .5f), style = w); drawOval(c, p(.32f, .08f), Size(s * .36f, s * .84f), style = w); l(.08f, .5f, .92f, .5f) }
        "nextjs" -> { drawRect(c, p(.06f, .14f), Size(s * .88f, s * .72f), style = w); l(.06f, .36f, .94f, .36f) }
        "disk" -> { drawRect(c, p(.08f, .2f), Size(s * .84f, s * .6f), style = w); l(.08f, .58f, .92f, .58f); drawCircle(c, s * .05f, p(.76f, .69f)) }
        "mem", "gpu" -> { drawRect(c, p(.24f, .24f), Size(s * .52f, s * .52f), style = w); for (i in 0..2) { val z = .32f + i * .18f; l(z, .04f, z, .2f); l(z, .8f, z, .96f); l(.04f, z, .2f, z); l(.8f, z, .96f, z) } }
        "search" -> { drawCircle(c, s * .3f, p(.4f, .4f), style = w); l(.62f, .62f, .92f, .92f) }
        "cdn" -> { drawCircle(c, s * .13f, p(.5f, .5f)); for (i in 0..5) { val a = Math.PI / 3 * i; l(.5f + Math.cos(a).toFloat() * .22f, .5f + Math.sin(a).toFloat() * .22f, .5f + Math.cos(a).toFloat() * .46f, .5f + Math.sin(a).toFloat() * .46f) } }
        "server" -> { for (i in 0..2) { drawRect(c, p(.1f, .08f + i * .3f), Size(s * .8f, s * .24f), style = w); drawCircle(c, s * .05f, p(.26f, .2f + i * .3f)) } }
        else -> { l(.3f, .2f, .06f, .5f); l(.06f, .5f, .3f, .8f); l(.7f, .2f, .94f, .5f); l(.94f, .5f, .7f, .8f); l(.58f, .15f, .42f, .85f) }
    } }

fun DrawScope.words(m: TextMeasurer, s: String, at: Offset, style: TextStyle, color: Color, maxW: Float = Float.MAX_VALUE, align: Float = 0f, lines: Int = 1, valign: Float = 0f): Size { val c = Constraints(maxWidth = maxW.coerceIn(1f, 100000f).toInt()); val r = m.measure(s, style.copy(color = color, textAlign = if (align == .5f) TextAlign.Center else TextAlign.Start), TextOverflow.Ellipsis, maxLines = lines, constraints = c); drawText(r, topLeft = Offset(at.x - r.size.width * align, at.y - r.size.height * valign)); return Size(r.size.width.toFloat(), r.size.height.toFloat()) }
fun DrawScope.arrow(c: Color, a: Offset, b: Offset, w: Float, head: Float = w * 4, dash: PathEffect? = null) { val d = b - a; val len = d.getDistance(); if (len < 1f) return; val u = d / len; val e = b - u * head * .8f; drawLine(c, a, e, w, pathEffect = dash); val n = Offset(-u.y, u.x) * head * .55f; drawPath(Path().apply { moveTo(b.x, b.y); lineTo((b - u * head + n).x, (b - u * head + n).y); lineTo((b - u * head - n).x, (b - u * head - n).y); close() }, c) }

/** Text inside a drawing grows with the system setting only as far as the drawing has room. */
@Composable fun capped(size: Float, most: Float = 1.2f): TextUnit { val f = LocalDensity.current.fontScale; return (if (f > most) size * most / f else size).sp }
@Composable fun fig(size: Int = 13, bold: Boolean = false) = Type.small.copy(fontSize = capped(size.toFloat()), lineHeight = capped(size * 1.22f), fontWeight = if (bold) Type.strong.fontWeight else Type.small.fontWeight)

/** Messages between machines. Each actor is a strand of fibre; a message is a pulse crossing between them. */
@Composable fun SeqFig(s: Seq) { val k = LocalInk.current; val m = rememberTextMeasurer(64); val motion = LocalMotion.current; var step by rememberSaveableInt(1); val pulse = remember { Animatable(1f) }
    LaunchedEffect(step) { if (motion) { pulse.snapTo(0f); pulse.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) } else pulse.snapTo(1f) }
    val st = fig(13); val stb = fig(13, true); val row = with(LocalDensity.current) { (46 * fontScale.coerceAtMost(1.6f)).dp }; val top = with(LocalDensity.current) { (34 * fontScale.coerceAtMost(1.6f)).dp }
    Column(Modifier.fillMaxWidth().background(k.wash).padding(horizontal = 14.dp, vertical = 16.dp)) { if (s.caption.isNotEmpty()) T(s.caption, Type.strong, modifier = Modifier.padding(bottom = 12.dp))
        Canvas(Modifier.fillMaxWidth().height(top + row * s.steps.size + 10.dp).semantics { contentDescription = s.steps.take(step).joinToString(". ") { "${s.actors[it.from]} to ${s.actors[it.to]}: ${it.text}${if (it.lost) ", lost" else ""}" } }) { val n = s.actors.size; val cw = size.width / n; fun x(i: Int) = cw * (i + .5f)
    val t = top.toPx(); val r = row.toPx()
            for (i in 0 until n) { words(m, s.actors[i], Offset(x(i), 0f), stb, k.ink, cw - 4.dp.toPx(), .5f); drawLine(k.ink.copy(alpha = .22f), Offset(x(i), t), Offset(x(i), size.height), 2.dp.toPx()); drawLine(k.accent, Offset(x(i), t), Offset(x(i), t + r * (step - .3f)), 3.dp.toPx()) }
            s.steps.take(step).forEachIndexed { j, e -> val y = t + r * (j + .72f); val f = if (j == step - 1) pulse.value else 1f; val a = Offset(x(e.from), y); val b = Offset(x(e.to), y); val c = if (e.lost) k.bad else k.ink
                if (e.from == e.to) { drawRect(k.accent, Offset(a.x - 5.dp.toPx(), y - 5.dp.toPx()), Size(10.dp.toPx(), 10.dp.toPx())); val right = e.from < n - 1 || n == 1; val mw = if (n == 1) size.width / 2 else if (right) minOf(cw * 1.8f, size.width - a.x - 12.dp.toPx()) else minOf(cw * 1.8f, a.x - 12.dp.toPx()); val box = m.measure(e.text, st, maxLines = 2, constraints = Constraints(maxWidth = mw.toInt())).size; drawRect(k.wash, Offset(if (right) a.x + 8.dp.toPx() else a.x - 12.dp.toPx() - box.width, y - box.height / 2f), Size(box.width + 6.dp.toPx(), box.height.toFloat())); if (right) words(m, e.text, Offset(a.x + 10.dp.toPx(), y), st, k.ink, mw, 0f, 2, .5f) else words(m, e.text, Offset(a.x - 10.dp.toPx(), y), st, k.ink, mw, 1f, 2, .5f) }
                else { val end = if (e.lost) lerp(a, b, .62f) else b; val p = lerp(a, end, f); arrow(c, a + Offset(if (b.x > a.x) 4.dp.toPx() else -4.dp.toPx(), 0f), p, 2.dp.toPx(), 9.dp.toPx()); if (f < 1f) drawCircle(k.accent, 6.dp.toPx(), p); if (e.lost && f == 1f) { val q = 6.dp.toPx(); drawLine(c, end + Offset(-q, -q), end + Offset(q, q), 3.dp.toPx()); drawLine(c, end + Offset(-q, q), end + Offset(q, -q), 3.dp.toPx()) }
                    val mid = (a.x + b.x) / 2; val mw = maxOf(kotlin.math.abs(b.x - a.x) - 10.dp.toPx(), size.width * .72f); val tw = m.measure(e.text, st, maxLines = 2, constraints = Constraints(maxWidth = mw.toInt())).size; val tx = mid.coerceIn(tw.width / 2f, size.width - tw.width / 2f); drawRect(k.wash, Offset(tx - tw.width / 2f - 2, y - 5.dp.toPx() - tw.height), Size(tw.width + 4f, tw.height.toFloat())); words(m, e.text, Offset(tx, y - 5.dp.toPx() - tw.height), st, c, mw, .5f, 2) } } }
        val note = s.steps[step - 1].note; Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(top = 6.dp)) { Rich(note.ifEmpty { "${step} of ${s.steps.size}" }, style = Type.small.copy(fontSize = 15.sp, lineHeight = 21.sp), color = if (note.isEmpty()) k.soft else k.ink) }
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { Act(if (step < s.steps.size) "Next message" else "Play again") { step = if (step < s.steps.size) step + 1 else 1 }; if (step < s.steps.size) Act("Show all") { step = s.steps.size } } } }
@Composable fun rememberSaveableInt(v: Int) = androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(v) }

/** One architecture through time. Blocks keep their identity, so you see what moved, what arrived and what left. */
@Composable fun ArchFig(a: Arch) { val k = LocalInk.current; val m = rememberTextMeasurer(64); var i by rememberSaveableInt(0); val motion = LocalMotion.current; val f = a.frames[i]
    val y0 = a.frames.minOf { fr -> fr.nodes.minOf { it.y } }; val rows = a.frames.maxOf { fr -> fr.nodes.maxOf { it.y } } + 1 - y0; val ids = remember(a) { a.frames.flatMap { fr -> fr.nodes.map { it.id } }.distinct() }; val t = rememberInfiniteTransition(label = "flow"); val ph by if (motion) t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "p") else remember { mutableFloatStateOf(.5f) }
    val pos = ids.associateWith { id -> val n = f.nodes.firstOrNull { it.id == id } ?: a.frames.firstNotNullOf { fr -> fr.nodes.firstOrNull { it.id == id } }; val on = f.nodes.any { it.id == id }; val sp = tween<Float>(if (motion) 480 else 0, easing = FastOutSlowInEasing); Triple(animateFloatAsState(n.x, sp, label = "x").value, animateFloatAsState(n.y, sp, label = "y").value, animateFloatAsState(if (on) 1f else 0f, sp, label = "a").value) }
    val st = fig(13, true); val h = with(LocalDensity.current) { (78 * fontScale.coerceIn(1f, 1.3f)).dp }
    Column(Modifier.fillMaxWidth().background(k.wash).padding(14.dp)) {
        Canvas(Modifier.fillMaxWidth().height(h * rows).semantics { contentDescription = f.caption + ". Blocks: " + f.nodes.joinToString { it.label } }) { val x0 = a.frames.minOf { fr -> fr.nodes.minOf { it.x } }; val cw = size.width / (a.frames.maxOf { fr -> fr.nodes.maxOf { it.x } } - x0 + 1).coerceAtLeast(2f); val pad = (size.width - cw * (a.frames.maxOf { fr -> fr.nodes.maxOf { it.x } } - x0 + 1)) / 2; val rh = h.toPx(); val bw = minOf(cw * .88f, 128.dp.toPx()); val bh = rh * .56f; fun c(id: String) = pos[id]!!.let { Offset(pad + cw * (it.first - x0 + .5f), rh * (it.second - y0 + .5f)) }
            for ((x, y) in f.edges) { val al = minOf(pos[x]!!.third, pos[y]!!.third); val p = c(x); val q = c(y); drawLine(k.ink.copy(alpha = .4f * al), p, q, 2.dp.toPx()); val z = lerp(p, q, (ph + (x.hashCode() and 7) / 8f) % 1f); drawCircle(k.accent.copy(alpha = al), 4.dp.toPx(), z) }
            for (id in ids) { val al = pos[id]!!.third; if (al < .02f) continue; val n = f.nodes.firstOrNull { it.id == id } ?: a.frames.firstNotNullOf { fr -> fr.nodes.firstOrNull { it.id == id } }; val o = c(id) - Offset(bw / 2, bh / 2); drawRect(kindColor(n.type).copy(alpha = al), o, Size(bw, bh)); val g = 16.dp.toPx(); val ci = kindInk(n.type).copy(alpha = al); glyph(n.type, o + Offset(8.dp.toPx(), bh / 2 - g / 2), g, ci); words(m, n.label.replace('_', ' '), o + Offset(8.dp.toPx() + g + 6.dp.toPx(), bh / 2), st, ci, bw - g - 18.dp.toPx(), 0f, 2, .5f) } }
        Box(Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(top = 8.dp)) { Rich(f.caption, style = Type.small.copy(fontSize = 15.sp, lineHeight = 21.sp)) }
        if (a.frames.size > 1) Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Act(if (i < a.frames.size - 1) "Next change" else "From the start") { i = (i + 1) % a.frames.size }; if (i > 0) Act("Back") { i-- }; Small("${i + 1} of ${a.frames.size}", Modifier.padding(start = 6.dp)) } } }
