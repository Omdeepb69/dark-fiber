package dev.darkfiber.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.darkfiber.core.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Renders the real screens to PNG. SHOTS=folder; ONLY=words limits it to names that contain one of them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class ShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val root = System.getProperty("root") ?: ".."
    private val only = System.getProperty("only").orEmpty().split(',').filter { it.isNotBlank() }
    private fun asset(f: String) = File(root, "app/src/main/assets/content/$f").takeIf { it.exists() }?.readText()

    /** [days] 0 is someone who just installed it. Otherwise: that many days of following the plan, mostly right. */
    private fun app(days: Int, theme: String): AppState { val dir = File(RuntimeEnvironment.getApplication().filesDir, "t${System.nanoTime()}").apply { mkdirs() }; val end = 1_798_646_400_000L; var t = end - days * Fsrs.DAY
        val a = AppState(lib(), Catalog(asset("covise.tsv")!!), Store(dir), { t }, true); a.log("set", "theme", theme); if (days > 0) a.log("set", "welcomed", "1"); val r = java.util.Random(2); val l = a.me
        repeat(days) { for (s in l.plan(30)) when (s.kind) { "review" -> l.due().take(30).forEach { l.log("card", it.id, if (r.nextInt(8) == 0) "1" else "3") }
            "doc" -> { val d = a.lib.docOf[s.id]!!; d.gates.forEach { g -> val c = (g as? Ask)?.concept ?: (g as? Num)?.concept ?: d.list("teaches").joinToString(","); l.log("gate", g.id, if (r.nextInt(5) == 0) "0" else "1", "$c|${if (g is Num) "+${human(g.answer)}" else "0"}") }; l.log("done", s.id, "1") }
            else -> l.log("pass", s.id, "1.0") }; t += Fsrs.DAY }
        t = end; return a }
    private fun lib() = shared ?: Library(::asset).also { shared = it }
    companion object { private var shared: Library? = null }

    private fun shot(name: String) { rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeBy(1500); rule.mainClock.advanceTimeByFrame() /* some simulations never come to rest */; val v = rule.activity.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); rule.runOnIdle { v.draw(android.graphics.Canvas(b)) }
        val d = System.getProperty("shots")?.let { File(it).apply { mkdirs() } } ?: return; File(d, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }
    private fun tour(prefix: String, days: Int, stops: List<Pair<String, Route>>, theme: String = "light") { val go = stops.filter { s -> only.isEmpty() || only.any { it in "$prefix-${s.first}" } }; assumeTrue(go.isNotEmpty())
        val a = app(days, theme); rule.mainClock.autoAdvance = false; rule.setContent { Root(a) }; for ((n, r) in go) { rule.runOnUiThread { a.nav.go(r); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }; repeat(2) { rule.mainClock.advanceTimeBy(700) }; shot("$prefix-$n") } }

    private val tabs = Route.tabs.filter { it.first != Route.Canvas /* drawn by a browser, see studio/walk.mjs */ }.map { it.second.lowercase() to it.first }
    private val pages = listOf("node" to Route.Node("kafka"), "node-db" to Route.Node("postgres"), "joined" to Route.Joined("fastapi-service", "postgres"), "unjoined" to Route.Joined("nginx", "postgres"), "guide" to Route.Read("g-review"), "project" to Route.Read("pr-first"), "welcome" to Route.Welcome, "place" to Route.Place, "search" to Route.Search, "lesson" to Route.Read("cache"), "paper" to Route.Read("p-raft"), "case" to Route.Read("c-feed"), "incident" to Route.Read("inc-github"), "interview" to Route.Read("v-first"), "mission" to Route.Mission("lose-a-replica"), "task" to Route.Task("lru"), "sim" to Route.Sim("raft"), "review" to Route.Review, "bench" to Route.Bench, "you" to Route.You, "estimate" to Route.Estimate("rps-from-users"), "index" to Route.Index("interviews"), "tasks" to Route.Index("tasks"))

    @Test fun fresh() = tour("fresh", 0, tabs + pages.take(3))
    @Test fun light() = tour("light", 45, tabs + pages)
    @Test fun dark() = tour("dark", 45, tabs + pages, "dark")
    @Test @Config(qualifiers = "w411dp-h3600dp-hdpi") fun tall() = tour("tall", 200, listOf("memory", "covise-first", "queue-curve", "cache", "api", "agreement", "p-raft", "p-dynamo", "c-feed", "inc-cloudflare", "v-first", "v-crash").map { it to Route.Read(it) })
    @Test @Config(qualifiers = "w411dp-h891dp-hdpi") fun sims() = tour("sim", 0, SIMS.keys.map { it to Route.Sim(it) })
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.5f) fun small() = tour("small", 45, tabs + pages)
    @Test @Config(qualifiers = "w1100dp-h800dp-land-mdpi") fun tablet() = tour("tablet", 45, tabs + pages)
    @Test @Config(qualifiers = "w891dp-h411dp-land-hdpi") fun landscape() = tour("land", 45, tabs + pages)
}
