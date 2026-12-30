package dev.darkfiber.ui

import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

val LocalApp = staticCompositionLocalOf<AppState> { error("no app") }

/** False for a screen that is sliding away. */
val LocalInFront = compositionLocalOf { true }
/** Icons of the status bar that can be read on [behind]. */
@Composable fun BarIcons(behind: Color) { val view = LocalView.current; val c = LocalContext.current; if (LocalInFront.current && !view.isInEditMode) { val light = behind.luminance() > .4f; LaunchedEffect(light) { (c as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = light } } } }
/** Covers what scrolls under the status bar, so that the time never lies on top of a sentence. Goes last into a Box around the screen. */
@Composable fun BarStrip(color: Color) { BarIcons(color); Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(color)) }

/** The strand a screen belongs to; it decides the colour of everything on it. */
fun strandOf(a: AppState, r: Route): Strand = when (r) { is Route.Read -> strand(a.lib.docOf[r.id]?.strand ?: 1); is Route.Mission -> strand(a.lib.missionOf[r.id]?.strand ?: 5); is Route.Task -> strand(a.lib.taskOf[r.id]?.strand ?: 1); is Route.Sim -> strand(SIMS[r.id]?.strand ?: 1); Route.Bench, Route.Book, Route.Canvas, is Route.Joined -> strand(3); is Route.Node -> strand(a.lib.docOf["n-" + r.type]?.strand ?: 3); Route.Now, Route.Welcome -> strand(a.me.nextLessons().firstOrNull()?.strand ?: 12); Route.Map -> strand(8); Route.Lab, Route.Pad -> strand(3); Route.Papers -> strand(6); Route.Defend, is Route.Estimate -> strand(7); is Route.Index -> strand(when (r.what) { "incidents", "cases", "interviews", "estimates" -> 7; else -> 3 }); else -> strand(1) }

@Composable fun Root(a: AppState) {
    val dark = when (a.theme) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }; val r = a.nav.top; val c = LocalContext.current; val motion = !a.motionOff
    CompositionLocalProvider(LocalApp provides a, LocalMotion provides motion) {
        BackHandler(a.nav.stack.size > 1) { a.nav.back() }; val saved = rememberSaveableStateHolder(); val shell = inkFor(strandOf(a, r), dark)
        CompositionLocalProvider(LocalInk provides shell) { Column(Modifier.fillMaxSize().background(shell.paper).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            Box(Modifier.weight(1f)) { AnimatedContent(r, transitionSpec = { val f = a.nav.forward; val tabs = targetState in Route.tabs.map { it.first } && initialState in Route.tabs.map { it.first }
                if (!motion) fadeIn(snap()) togetherWith fadeOut(snap()) else if (tabs) fadeIn(tween(140)) togetherWith fadeOut(tween(90)) else (slideInHorizontally(tween(240, easing = LinearOutSlowInEasing)) { if (f) it / 5 else -it / 5 } + fadeIn(tween(170))) togetherWith (slideOutHorizontally(tween(200)) { if (f) -it / 8 else it / 8 } + fadeOut(tween(110))) }, contentKey = { it.key }, label = "screen") { route ->
                saved.SaveableStateProvider(route.key) { CompositionLocalProvider(LocalInk provides inkFor(strandOf(a, route), dark), LocalInFront provides (route.key == r.key)) { Box(Modifier.fillMaxSize().background(LocalInk.current.paper)) { Screen(a, route) } } } }
                PeekSheet(a) }
            if (r != Route.Canvas && r in Route.tabs.map { it.first }) Tabs(a, r) } } }
    val view = LocalView.current; val lightNav = !dark && r != Route.Map
    if (!view.isInEditMode) SideEffect { (c as? Activity)?.window?.let { w -> WindowCompat.getInsetsController(w, view).isAppearanceLightNavigationBars = lightNav; /* newer Androids shade the bar themselves */ @Suppress("DEPRECATION") if (Build.VERSION.SDK_INT < 29) w.navigationBarColor = if (lightNav) 0xE6FFFFFF.toInt() else 0xCC0B0B0C.toInt() } }
}

@Composable private fun Tabs(a: AppState, r: Route) { val k = if (r == Route.Map) inkFor(strand(8), true) else LocalInk.current; val bg = if (r == Route.Map) Color(0xFF0B0B0C) else k.paper
    Column(Modifier.fillMaxWidth().background(bg)) { Hair(color = k.hair); Row(Modifier.navigationBarsPadding().fillMaxWidth().height(58.dp).padding(horizontal = 8.dp)) { for ((t, n) in Route.tabs) { val on = t == r
        Box(Modifier.weight(n.length + 3f).fillMaxHeight().tap(n, Role.Tab) { if (t == Route.Canvas) a.nav.go(t) else a.nav.tab(t) }.semantics { selected = on }.drawBehind { if (on) drawRect(k.ink, Offset(size.width * .2f, 0f), Size(size.width * .6f, 4.dp.toPx())) }, Alignment.Center) { T(n, (if (on) Type.strong else Type.ui).copy(fontSize = capped(15f, 1f)), if (on) k.ink else k.soft, max = 1) } } } } }

@Composable private fun Screen(a: AppState, r: Route) { when (r) {
    Route.Book -> BookScreen(a); Route.Canvas -> CanvasScreen(a); is Route.Node -> NodeScreen(a, r.type); is Route.Joined -> JoinedScreen(a, r.from, r.to)
    Route.Now -> NowScreen(a); Route.Map -> CableScreen(a); Route.Lab -> LabScreen(a); Route.Papers -> PapersScreen(a); Route.Defend -> DefendScreen(a); is Route.Read -> ReadScreen(a, r.id); is Route.Mission -> MissionScreen(a, r.id); is Route.Task -> TaskScreen(a, r.id); is Route.Sim -> SimScreen(a, r.id)
    is Route.Index -> IndexScreen(a, r.what); Route.Bench -> BenchScreen(a); Route.Review -> ReviewScreen(a); Route.You -> YouScreen(a); Route.Welcome -> WelcomeScreen(a); Route.Place -> PlaceScreen(a); Route.Search -> SearchScreen(a); Route.Pad -> PadScreen(a); is Route.Estimate -> EstimateScreen(a, r.id) } }

@Composable private fun PeekSheet(a: AppState) { val p = a.sheet; val c = LocalContext.current; Sheet(p != null, { a.sheet = null }) { when (p) {
    is Peek.OfConcept -> { val k = a.lib.conceptOf[p.id]; if (k != null) { val s = strand(k.strand); Small(listOf(s.name, k.seconds).filter { it.isNotBlank() }.joinToString("  ·  ")); H(k.name, Type.h2, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)); Rich(k.text)
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) { for (f in dev.darkfiber.core.Facet.entries) { val v = a.me.facet(k.id, f) ?: continue; Column(Modifier.padding(end = 18.dp)) { Small(f.label); Signal(v, Modifier.padding(top = 5.dp).size(54.dp, 6.dp)) } } }
        if (k.needs.isNotEmpty()) { Small("Builds on", Modifier.padding(top = 16.dp)); for (n in k.needs) a.lib.conceptOf[n]?.let { Link(it.name) { a.sheet = Peek.OfConcept(n) } } }
        a.lib.lessonOfConcept[k.id]?.let { l -> if (a.nav.top != Route.Read(l.id)) Block("Open “${l.title}”", Modifier.padding(top = 14.dp)) { a.sheet = null; a.open(l) } } } }
    is Peek.OfSource -> { val s = a.lib.sources[p.key]; if (s != null) { Small("${s.venue}, ${s.year}"); H(s.title, Type.h3, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)); Small(s.authors); a.lib.papers.firstOrNull { it.meta["source"] == s.key }?.let { d -> if (a.nav.top != Route.Read(d.id)) Block("Read it here, step by step", Modifier.padding(top = 16.dp)) { a.sheet = null; a.open(d) } }; Link("Open the original") { browse(c, s.url) } } }
    null -> {} } } }
