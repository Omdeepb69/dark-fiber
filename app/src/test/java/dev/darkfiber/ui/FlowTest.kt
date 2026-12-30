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

    @Test fun firstMinutes() { start(Route.Welcome, false); tap("Build your first system"); assertEquals(Route.Read("pr-first"), a.nav.top); assertTrue(sees("Draw it")); rule.runOnUiThread { a.nav.back() }; settle(); assertEquals(Route.Book, a.nav.top); tap("Today"); tap("Start"); assertEquals(Route.Read("memory"), a.nav.top)
        val d = a.lib.docOf["memory"]!!; val q = d.gates.first() as Ask; assertTrue(sees("How long does one round trip")); val later = (d.blocks.last { it is Para } as Para).text.take(30); assertFalse("the end is hidden until the question is answered", sees(later))
        val right = q.options.first { it.right }.text; tap(right.take(20), true); shot("chosen"); tap("Commit"); assertEquals(1, a.me.answers.size); shot("answered"); assertFalse("the solution is on screen", sees("Commit") && !sees("The ladder")); rule.runOnUiThread { a.nav.back() }; settle(); shot("back"); assertTrue(sees("Continue")); Thread.sleep(200); assertEquals(1, reload().answers.size) }

    /** No shortcuts: finds each question on the screen, sees its options, taps one, commits. */
    @Test fun everyQuestionOfTheFirstStrandIsAnsweredByTapping() { start(Route.Now); for (d in a.lib.strandLessons(1)) { rule.runOnUiThread { a.nav.go(Route.Read(d.id)) }; settle(); for (g in d.gates) { for (bar in listOf("A question is waiting", "Choose your answer")) if (rule.onAllNodes(hasText(bar)).fetchSemanticsNodes().isNotEmpty()) { rule.mainClock.autoAdvance = true; tap(bar); rule.waitForIdle(); rule.mainClock.autoAdvance = false }
            val where = "${d.id}, ${g.id}"; val name = when (g) { is Ask -> { for (o in g.options) assertTrue("$where: no option “${o.text}”", sees(plain(o.text))); val n = g.options.count { o -> runCatching { rule.onAllNodes(hasText(plain(o.text), true)).onFirst().assertIsDisplayed() }.isSuccess }; assertTrue("$where: only $n options are on the screen", n >= 2); g.options.filter { it.right }.map { plain(it.text) } }
                is Num -> { val c = choices(g).map { human(it) + " " + g.unit }; for (o in c) rule.onNode(hasText(o.trim())).assertIsDisplayed(); listOf((human(g.answer) + " " + g.unit).trim()) }; else -> listOf("I have it in my head. Show the points") }
            for (t in name) tap(t); if (g is Write) { tap(plain(g.points[0])); tap("Record it") } else { if (d.id == "memory") shot("tapped-${g.id.substringAfter('/')}"); tap("Commit") }; assertTrue("$where was not taken", g.id in a.me.answers) }
        scrolling { rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Light it")) }; settle(); tap("Done"); assertTrue(d.id in a.me.done) } }

    /** Every question of every page shows as many options as it has. */
    @Test fun noQuestionIsWithoutItsOptions() { var n = 0; val qs = Library(::asset).docs.flatMap { it.gates }.filterIsInstance<Ask>(); val now = androidx.compose.runtime.mutableStateOf(qs[0]); a = AppState(Library(::asset), Catalog(asset("covise.tsv")!!), Store(dir), motionOff = true); rule.setContent { androidx.compose.runtime.CompositionLocalProvider(LocalApp provides a) { androidx.compose.runtime.key(now.value.id) { AskView(now.value, null) { _, _ -> } } } }
        for (q in qs) { rule.runOnUiThread { now.value = q }; rule.waitForIdle(); for (o in q.options) { val b = rule.onAllNodes(hasText(plain(o.text), true)).fetchSemanticsNodes(); assertTrue("${q.id}: “${o.text}” is missing", b.any { it.size.height > 20 }); n++ } }; println("$n options of ${qs.size} questions are drawn") }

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

    private fun scrollTo(t: String) { scrolling { rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(t, true)) }; settle() }

    /** From the question on the first page to the page of a block, and to one of its neighbours. */
    @Test fun theHandbookLeadsFromBlockToBlock() { start(Route.Book); assertTrue(sees("Yes. The FastAPI service can send messages to Apache Kafka")); tap("Apache Kafka?"); assertTrue(sees("Who is called?")); tap("PostgreSQL"); assertTrue(sees("calls PostgreSQL over SQL")); tap("See what travels"); assertEquals(Route.Joined("fastapi-service", "postgres"), a.nav.top); shot("joined"); assertTrue(sees("What travels"))
        tap("Turn it round"); assertTrue(sees("Not this way round")); shot("round"); rule.runOnUiThread { a.nav.back() }; settle(); scrollTo("Background worker"); tap("Background worker"); assertEquals(Route.Node("worker"), a.nav.top); shot("node"); assertTrue(sees("Watch it work")); scrollTo("Every setting"); shot("node-settings"); scrollTo("Who can connect to it"); assertTrue(sees("It listens to no requests")) }

    /** Every page of the handbook and every connection can be drawn without an error. */
    @Test fun everyPageOfTheHandbookOpens() { start(Route.Book); var n = 0; val all = a.cat.blocks.map { Route.Node(it.type) } + a.joins.all.map { Route.Joined(it.from, it.to) }.distinct() + a.cat.blocks.flatMap { x -> a.cat.blocks.filter { y -> a.joins.of(x.type, y.type).isEmpty() }.take(3).map { y -> Route.Joined(x.type, y.type) } } + (a.lib.guides + a.lib.projects).map { Route.Read(it.id) }
        for (r in all) { rule.runOnUiThread { a.nav.swap(r) }; repeat(2) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(400) }; assertTrue("${r.key} is empty", rule.onAllNodes(hasText("", true)).fetchSemanticsNodes().size > 4); n++ }; println("$n pages opened") }

    @Test fun aDrawingIsJudged() { a = AppState(Library(::asset), Catalog(asset("covise.tsv")!!), Store(dir), motionOff = true); a.log("set", "welcomed", "1"); val c = a.lib.docOf["pr-first"]!!.blocks.filterIsInstance<Drawn>().single(); rule.setContent { androidx.compose.runtime.CompositionLocalProvider(LocalApp provides a, LocalInk provides inkFor(strand(3), false)) { DrawnView(a, c) } }
        rule.onNodeWithText("Check the drawing on my canvas").performClick(); rule.waitForIdle(); assertTrue(sees("There is nothing to look at yet")); val good = a.joins.of("fastapi-service", "postgres")[0].design; a.store.text("studio-design:first", good.substringBefore("edges:") + "edges: []\n"); Thread.sleep(200); rule.onNodeWithText("Check the drawing on my canvas").performClick(); rule.waitForIdle(); assertFalse(c.id in a.me.passed)
        a.store.text("studio-design:first", good); Thread.sleep(200); rule.onNodeWithText("Check again").performClick(); rule.waitForIdle(); assertTrue(c.id in a.me.passed); assertTrue(sees("Your design has everything it needs")) }

    /** A phone with an old browser part gets an explanation and the simple bench, not a white screen. */
    @Test fun anOldPhoneIsToldWhy() { org.robolectric.shadows.ShadowWebView.setCurrentWebViewPackage(android.content.pm.PackageInfo().apply { packageName = "com.google.android.webview"; versionName = "61.0.3163.98" }); try { start(Route.Canvas); assertTrue(sees("needs a newer browser part")); shot("old"); tap("Open the simple bench"); assertEquals(Route.Bench, a.nav.top) } finally { org.robolectric.shadows.ShadowWebView.setCurrentWebViewPackage(null) } }
}
