package dev.darkfiber.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.darkfiber.core.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Uses the app as a person would: taps, types, leaves, comes back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class FlowTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(RuntimeEnvironment.getApplication().filesDir, "f${System.nanoTime()}").apply { mkdirs() } }
    private fun asset(f: String) = File(System.getProperty("root") ?: "..", "app/src/main/assets/content/$f").takeIf { it.exists() }?.readText()
    private lateinit var a: AppState
    private fun start(r: Route, welcomed: Boolean = true) { a = AppState(Library(::asset), Catalog(asset("covise.tsv")!!), Store(dir), motionOff = true); a.log("set", "theme", "light"); if (welcomed) a.log("set", "welcomed", "1"); a.nav.swap(r); rule.mainClock.autoAdvance = false; rule.setContent { Root(a) }; settle() }
    private fun settle() { repeat(4) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); org.robolectric.shadows.ShadowLooper.idleMainLooper(5, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(500) } }
    private fun until(what: String, ms: Long = 25_000, f: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!f()) { if (System.currentTimeMillis() > end) { shot("stuck"); fail("never: $what") }; Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100) }; settle() }
    private fun tap(t: String, sub: Boolean = false) { val n = rule.onAllNodes(hasText(t, sub) and hasClickAction()); val x = if (n.fetchSemanticsNodes().isNotEmpty()) n.onFirst() else rule.onAllNodes(hasAnyDescendant(hasText(t, sub)) and hasClickAction()).onLast(); if (free) scrolling { runCatching { x.performScrollTo() } }; settle(); x.performClick(); settle() }
    private var free = true
    /** Scrolling waits for frames, so the clock has to run by itself meanwhile. */
    private fun scrolling(f: () -> Unit) { rule.mainClock.autoAdvance = true; try { f() } finally { rule.mainClock.autoAdvance = false } }
    private fun sees(t: String) = rule.onAllNodes(hasText(t, true)).fetchSemanticsNodes().isNotEmpty()
    private fun shot(n: String) { val d = System.getProperty("shots")?.let { File(it).apply { mkdirs() } } ?: return; val v = rule.activity.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); rule.runOnIdle { v.draw(android.graphics.Canvas(b)) }; File(d, "flow-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }
    private fun reload() = Learner(a.lib, {}).also { it.load(Store(dir).lines().asSequence()) }

    @Test fun firstMinutes() { start(Route.Welcome, false); tap("Start from the beginning"); assertEquals(Route.Now, a.nav.top.let { if (it is Route.Read) Route.Now else it }); if (a.nav.top == Route.Now) tap("Start"); assertEquals(Route.Read("memory"), a.nav.top)
        val d = a.lib.docOf["memory"]!!; val q = d.gates.first() as Ask; assertTrue(sees("How long does one round trip")); val later = (d.blocks.last { it is Para } as Para).text.take(30); assertFalse("the end is hidden until the question is answered", sees(later))
        val right = q.options.first { it.right }.text; tap(right.take(20), true); shot("chosen"); tap("Commit"); assertEquals(1, a.me.answers.size); shot("answered"); assertFalse("the solution is on screen", sees("Commit") && !sees("The ladder")); rule.runOnUiThread { a.nav.back() }; settle(); shot("back"); assertTrue(sees("Continue")); Thread.sleep(200); assertEquals(1, reload().answers.size) }

    @Test fun aLessonFromEndToEnd() { start(Route.Read("percentiles")); val d = a.lib.docOf["percentiles"]!!; for (g in d.gates) { rule.runOnUiThread { a.log("gate", g.id, "1.0", "percentiles|+${(g as? Ask)?.let { q -> q.options.indexOfFirst { it.right } } ?: 1}") }; settle() }
        scrolling { rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Light it")) }; settle(); shot("end"); tap("Done"); assertTrue(sees("Lit")); settle(); shot("lit"); assertTrue("percentiles" in a.me.done); assertTrue(a.me.due().isNotEmpty())
        rule.runOnUiThread { a.nav.tab(Route.Now) }; settle(); rule.runOnUiThread { a.nav.go(Route.Review) }; settle(); val n = a.me.due().size; tap("Show the answer"); shot("card"); tap("Good"); assertEquals(n - 1, a.me.due().size) }

    @Test fun codeIsRunAndChecked() { start(Route.Task("lru")); tap("Run the checks"); until("checks") { sees("checks pass") }; assertTrue(sees("want")); shot("wrong"); assertFalse("lru" in a.me.passed)
        val t = a.lib.taskOf["lru"]!!; rule.onNode(hasSetTextAction()).performTextReplacement(t.solution); settle(); tap("Run the checks"); until("pass") { sees("All ") }; shot("right"); assertTrue("lru" in a.me.passed)
        rule.onNode(hasSetTextAction()).performTextReplacement("while True:\n    pass"); settle(); tap("Run the checks"); until("a stop") { sees("steps") || sees("too long") || sees("stopped") }; shot("endless") }

    @Test fun aMissionIsLostAndWon() { start(Route.Mission("lose-a-replica")); tap("Open the system"); shot("bench"); tap("Face the test"); until("a verdict") { sees("Not yet") }; shot("lost"); tap("Change the design"); assertFalse("lose-a-replica" in a.me.passed)
        Thread.sleep(200); rule.runOnUiThread { a.nav.home() }; settle(); a.store.text("mission-lose-a-replica", a.lib.missionOf["lose-a-replica"]!!.solution); Thread.sleep(200); rule.runOnUiThread { a.nav.go(Route.Mission("lose-a-replica")) }; settle(); if (sees("Open the system")) tap("Open the system"); tap("Face the test"); shot("again"); until("a win") { sees("It held") }; shot("won"); assertTrue("lose-a-replica" in a.me.passed) }

    @Test fun theBenchRunsAndTakesFaults() { start(Route.Bench); free = false; tap("Run"); until("frames") { sees("answered") }; repeat(12) { rule.mainClock.advanceTimeBy(1000); Thread.sleep(60) }; settle(); shot("running"); tap("Pause"); free = true; tap("Review"); assertTrue(sees("Where it will give out")); shot("review"); rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(); tap("Add"); assertTrue(sees("Edge and ingress")); shot("add"); tap("Apache Kafka", true); assertTrue(a.design!!.nodes.any { it.type == "kafka" }); shot("added") }

    @Test fun ideasOpenAndSearchFinds() { start(Route.Search); rule.onNode(hasSetTextAction()).performTextInput("quorum"); settle(); assertTrue(sees("Quorums") || sees("Quorum")); shot("search"); tap("Quorum", true); assertNotNull(a.sheet); shot("idea") }

    @Test fun thePadPrints() { start(Route.Pad); tap("Run"); until("output") { sees("63% of requests") }; shot("pad") }

    @Test fun findingYourLevelGoesThroughAllStrands() { start(Route.Place, true); var n = 0; while (a.nav.top == Route.Place && n < 60) { val b = rule.onAllNodes(hasText("Commit") and hasClickAction()).fetchSemanticsNodes(); if (b.isEmpty()) break; rule.onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Selected) and hasClickAction()).onFirst().performClick(); settle(); tap("Commit"); n++; if (sees("Next")) tap("Next") }; println("placement: $n questions, ${a.me.done.size} lessons skipped"); shot("placed"); assertTrue(n >= 3) }

    @Test fun youCanTakeYourDataAlong() { start(Route.You); scrolling { rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("About")) }; settle(); shot("you"); a.log("done", "memory", "1"); Thread.sleep(200); val copy = a.store.export(); a.store.wipe(); assertTrue(a.store.merge(copy) > 0); assertTrue("memory" in reload().done) }
}
