package dev.darkfiber.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

val EDGE = 22.dp

@Composable fun T(text: String, style: TextStyle = Type.ui, color: Color = LocalInk.current.ink, modifier: Modifier = Modifier, max: Int = Int.MAX_VALUE, align: TextAlign = TextAlign.Unspecified) = BasicText(text, modifier, style.copy(color = color, textAlign = align), maxLines = max, overflow = TextOverflow.Ellipsis)
@Composable fun T(text: AnnotatedString, style: TextStyle = Type.ui, color: Color = LocalInk.current.ink, modifier: Modifier = Modifier, inline: Map<String, InlineTextContent> = emptyMap()) = BasicText(text, modifier, style.copy(color = color), inlineContent = inline)
/** Headings are announced as such, and shrink rather than break a word. */
@Composable fun H(text: String, style: TextStyle = Type.title, color: Color = LocalInk.current.ink, modifier: Modifier = Modifier) { BoxWithConstraints(modifier.semantics(true) { heading() }) {
    val m = androidx.compose.ui.text.rememberTextMeasurer(8); val w = constraints.maxWidth; val fit = remember(text, style, w, LocalDensity.current.fontScale) { var s = style; val words = text.split(' '); var k = 0
        while (k++ < 14 && words.any { m.measure(it, s, softWrap = false, maxLines = 1).size.width > w }) s = s.copy(fontSize = s.fontSize * .93f, lineHeight = s.lineHeight * .93f); s }
    BasicText(text, style = fit.copy(color = color)) } }

fun Modifier.tap(label: String? = null, role: Role = Role.Button, enabled: Boolean = true, onLong: (() -> Unit)? = null, onClick: () -> Unit) = composed {
    val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState(); val a by animateFloatAsState(if (down) .55f else if (enabled) 1f else .35f, tween(if (down) 40 else 160), label = "press")
    @OptIn(ExperimentalFoundationApi::class) this.graphicsLayer { alpha = a }.combinedClickable(src, null, enabled, label, role, onLongClick = onLong, onClick = onClick) }

@Composable fun rememberTick(): () -> Unit { val h = LocalHapticFeedback.current; return { h.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }

/** The one main action on a screen: a solid block. */
@Composable fun Block(text: String, modifier: Modifier = Modifier, fill: Color = LocalInk.current.ink, color: Color = LocalInk.current.paper, enabled: Boolean = true, note: String? = null, onClick: () -> Unit) =
    Row(modifier.fillMaxWidth().heightIn(min = 58.dp).tap(enabled = enabled, onClick = onClick).background(fill).padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(text, Type.button, color, Modifier.weight(1f, false)); if (note != null) T(note, Type.small, color.copy(alpha = .8f), Modifier.padding(start = 14.dp)) }
/** Everything else is an underlined word. */
@Composable fun Link(text: String, modifier: Modifier = Modifier, color: Color = LocalInk.current.ink, enabled: Boolean = true, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 48.dp).tap(enabled = enabled, onClick = onClick), Alignment.CenterStart) { T(text, Type.strong.copy(textDecoration = TextDecoration.Underline), color) }
@Composable fun Small(text: String, modifier: Modifier = Modifier, color: Color = LocalInk.current.soft) = T(text, Type.small, color, modifier)
@Composable fun Hair(modifier: Modifier = Modifier, color: Color = LocalInk.current.hair) = Box(modifier.fillMaxWidth().height(1.dp).background(color))

/** A tappable line in a list: a title, a sentence, and something small at the right. */
@Composable fun Line(title: String, sub: String? = null, right: String? = null, lead: (@Composable () -> Unit)? = null, dim: Boolean = false, color: Color = LocalInk.current.ink, subColor: Color = LocalInk.current.soft, hair: Color = LocalInk.current.hair, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Column(modifier.fillMaxWidth().tap(onClick = onClick)) { Row(Modifier.fillMaxWidth().padding(vertical = 13.dp).alpha(if (dim) .55f else 1f), verticalAlignment = Alignment.CenterVertically) { if (lead != null) { lead(); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) { T(title, Type.strong.copy(fontSize = 17.sp), color); if (sub != null) T(plain(sub), Type.small, subColor, Modifier.padding(top = 2.dp)) }; if (right != null) T(right, Type.small, subColor, Modifier.padding(start = 12.dp)) }; Hair(color = hair) }

/** A choice among a few words, as text on a line. */
@Composable fun <V> Choice(options: List<Pair<V, String>>, value: V, modifier: Modifier = Modifier, color: Color = LocalInk.current.ink, onPick: (V) -> Unit) { val tick = rememberTick()
    Row(modifier.horizontalScroll(rememberScrollState())) { for ((v, t) in options) { val on = v == value; Box(Modifier.heightIn(min = 48.dp).tap(t, Role.Tab) { if (!on) { tick(); onPick(v) } }.semantics { selected = on }.padding(end = 20.dp), Alignment.CenterStart) { T(t, if (on) Type.strong else Type.ui, if (on) color else color.copy(alpha = .72f), Modifier.drawBehind { if (on) drawRect(color, Offset(0f, size.height + 3.dp.toPx()), Size(size.width, 3.dp.toPx())) }) } } } }

@Composable fun Slide(label: String, value: Float, range: ClosedFloatingPointRange<Float>, show: String, modifier: Modifier = Modifier, steps: Int = 0, color: Color = LocalInk.current.ink, onChange: (Float) -> Unit) { val tick = rememberTick(); val ch by rememberUpdatedState(onChange); val v by rememberUpdatedState(value); val fill = color
    Column(modifier.fillMaxWidth()) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { T(label, Type.small, color.copy(alpha = .85f), Modifier.weight(1f)); T(show, Type.num, color, Modifier.padding(start = 10.dp)) }
        fun set(f: Float) { val x = range.start + f.coerceIn(0f, 1f) * (range.endInclusive - range.start); val y = if (steps > 0) { val st = (range.endInclusive - range.start) / steps; range.start + ((x - range.start) / st).roundToInt() * st } else x; if (y != v) { if (steps > 0) tick(); ch(y) } }
        Box(Modifier.fillMaxWidth().height(44.dp).semantics { contentDescription = label; stateDescription = show; progressBarRangeInfo = ProgressBarRangeInfo(value, range, steps); setProgress { ch(it.coerceIn(range)); true } }
            .pointerInput(range, steps) { detectTapGestures { set((it.x - 10.dp.toPx()) / (size.width - 20.dp.toPx())) } }.pointerInput(range, steps) { detectHorizontalDragGestures { c, _ -> c.consume(); set((c.position.x - 10.dp.toPx()) / (size.width - 20.dp.toPx())) } }
            .drawBehind { val f = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f); val a = 10.dp.toPx(); val w = size.width - 2 * a; val y = size.height / 2; drawRect(fill.copy(alpha = .22f), Offset(0f, y - 1.5.dp.toPx()), Size(size.width, 3.dp.toPx())); drawRect(fill, Offset(0f, y - 1.5.dp.toPx()), Size(a + w * f, 3.dp.toPx())); drawRect(fill, Offset(a + w * f - 5.dp.toPx(), y - 13.dp.toPx()), Size(10.dp.toPx(), 26.dp.toPx())) }) } }

/** Small actions in a row that wraps, used by the experiments. */
@OptIn(ExperimentalLayoutApi::class) @Composable fun Acts(vararg a: Pair<String, (() -> Any?)?>, modifier: Modifier = Modifier, color: Color = LocalInk.current.ink) = FlowRow(modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { for ((t, f) in a) Act(t, enabled = f != null, color = color) { f?.invoke() } }
@Composable fun Act(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, on: Boolean = false, color: Color = LocalInk.current.ink, back: Color = LocalInk.current.paper, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 46.dp).tap(enabled = enabled, onClick = onClick).background(if (on) color else color.copy(alpha = .11f)).padding(horizontal = 15.dp, vertical = 11.dp), Alignment.Center) { T(text, Type.small.copy(fontWeight = Type.strong.fontWeight, fontSize = 15.sp), if (on) back else color) }

@Composable fun Stat(value: String, label: String, modifier: Modifier = Modifier, color: Color = LocalInk.current.ink, sub: Color = LocalInk.current.soft) = Column(modifier) { T(value, Type.h3.copy(fontFamily = Mono, letterSpacing = 0.sp), color, max = 1); T(label, Type.small.copy(fontSize = 13.sp, lineHeight = 16.sp), sub) }

/** A panel from below. Back, a drag down and a tap outside all close it. */
@Composable fun Sheet(open: Boolean, onClose: () -> Unit, color: Color = LocalInk.current.paper, content: @Composable ColumnScope.() -> Unit) { val motion = LocalMotion.current
    val last = remember { mutableStateOf(content) }; if (open) last.value = content
    AnimatedVisibility(open, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) { Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .5f)).pointerInput(Unit) { detectTapGestures { onClose() } }) }
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.BottomCenter) { val mh = maxHeight * .88f; AnimatedVisibility(open, enter = if (motion) slideInVertically(tween(260, easing = LinearOutSlowInEasing)) { it } else fadeIn(), exit = if (motion) slideOutVertically(tween(180, easing = FastOutLinearInEasing)) { it } else fadeOut()) {
        androidx.activity.compose.BackHandler(open) { onClose() }; var drag by remember { mutableFloatStateOf(0f) }
        Column(Modifier.offset { IntOffset(0, drag.roundToInt()) }.widthIn(max = 640.dp).fillMaxWidth().heightIn(max = mh).background(color).pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding().imePadding()) {
            Box(Modifier.fillMaxWidth().height(30.dp).semantics { contentDescription = "Close"; onClick { onClose(); true } }.pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { if (drag > 140) onClose(); drag = 0f }) { _, d -> drag = (drag + d).coerceAtLeast(0f) } }, Alignment.Center) { Box(Modifier.size(44.dp, 4.dp).background(LocalInk.current.ink.copy(alpha = .35f))) }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = EDGE, end = EDGE, bottom = 24.dp)) { last.value(this) } } } } }

/** A bar of signal strength: how brightly something is lit. */
@Composable fun Signal(v: Double, modifier: Modifier = Modifier.size(34.dp, 6.dp), color: Color = LocalInk.current.accent, track: Color = LocalInk.current.hair) = Box(modifier.semantics { contentDescription = "${(v * 100).roundToInt()} percent" }.drawBehind { drawRect(track); drawRect(color, size = Size(size.width * v.toFloat().coerceIn(0f, 1f), size.height)) })
@Composable fun Mark(done: Boolean, color: Color = LocalInk.current.accent, modifier: Modifier = Modifier) = Box(modifier.size(14.dp).drawBehind { if (done) drawCircle(color) else drawCircle(color, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()), radius = size.minDimension / 2 - 1.dp.toPx()) })

/** A loop for simulations: calls [step] with seconds since the last frame while [on]. */
@Composable fun Ticker(on: Boolean, step: (Float) -> Unit) { val f by rememberUpdatedState(step); LaunchedEffect(on) { if (!on) return@LaunchedEffect; var last = withFrameNanos { it }; while (true) withFrameNanos { n -> val dt = ((n - last) / 1e9f).coerceAtMost(.1f); last = n; f(dt) } } }
