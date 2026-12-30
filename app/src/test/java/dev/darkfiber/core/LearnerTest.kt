package dev.darkfiber.core

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class LearnerTest {
    private val lib = Library { f -> File(System.getProperty("root") ?: ".", "app/src/main/assets/content/$f").takeIf { it.exists() }?.readText() }
    private var t = 1_790_000_000_000L
    private val file = ArrayList<String>()
    private fun learner() = Learner(lib, { file += it }, { t })
    private fun Learner.read(id: String, right: Boolean = true) { val d = lib.docOf[id]!!; d.gates.forEach { g -> val c = when (g) { is Ask -> g.concept; is Num -> g.concept; else -> null } ?: d.list("teaches").joinToString(","); log("gate", g.id, if (right) "1.0" else "0.0", "$c|0") }; log("done", id, "1") }

    @Test fun intervalsGrowAndForgettingShortensThem() { var s = Fsrs.next(null, 3, 0); var last = 0.0; repeat(6) { val now = s.due; assertEquals(.9, Fsrs.recall(s, now), .01); s = Fsrs.next(s, 3, now); assertTrue(s.s > last * 1.3); last = s.s }; assertTrue("after 7 good answers: $last days", last in 100.0..3000.0)
        s = Fsrs.State(40.0, s.d, 0, 4, 0); val f = Fsrs.next(s, 1, s.due); assertTrue(f.s < s.s / 5); val h = Fsrs.next(s, 2, s.due); val e = Fsrs.next(s, 4, s.due); val g = Fsrs.next(s, 3, s.due); assertTrue(h.s < g.s && g.s < e.s) }

    @Test fun aFreshLearnerIsDarkAndHasAWayIn() { val l = learner(); assertEquals(0.0, lib.concepts.sumOf { l.signal(it.id) }, 0.0); assertTrue(l.due().isEmpty()); val p = l.plan(25); println(p); assertEquals("doc", p[0].kind); assertTrue(l.ready(lib.docOf[p[0].id]!!)); assertEquals(0, l.streak()) }

    @Test fun replayGivesTheSameState() { val l = learner(); l.read("memory"); l.read("threads", false); for (c in l.due()) l.log("card", c.id, "3"); l.log("try", "percentile", "0"); t += Fsrs.DAY; l.log("pass", "percentile", "1.0"); l.log("est", "x", "1.0"); l.log("set", "level", "2")
        val m = learner(); m.load(file.asSequence() + "torn\tli"); for (c in lib.concepts) assertEquals(l.signal(c.id), m.signal(c.id), 1e-9); assertEquals(l.plan(25), m.plan(25)); assertEquals(2, m.streak()); assertEquals("2", m.settings["level"]) }

    @Test fun lightFadesAndPracticeKeepsItLonger() { val l = learner(); l.read("percentiles"); for (c in l.due()) l.log("card", c.id, "3"); val c = "percentiles"; val a = l.signal(c); l.log("pass", "percentile", "1.0"); val b = l.signal(c); assertTrue(b > a); t += 60 * Fsrs.DAY; val z = l.signal(c); println("percentiles $a, with practice $b, after 60 days $z"); assertTrue(z < b); assertTrue(z > .1) }

    @Test fun wrongAnswersGiveLessLight() { val a = learner(); a.read("cache"); val b = learner(); b.read("cache", false); assertTrue(a.signal("caching") > b.signal("caching") + .1) }

    /** Someone who follows the plan every day: does it end, does it visit everything, does it stay varied? */
    @Test fun followingThePlanLeadsThroughEverything() { val plan = lib.docs.filter { it.kind !in setOf("node", "guide", "project") } /* the handbook is for looking things up */; val l = learner(); var day = 0; val seen = HashMap<String, Int>(); val strands = ArrayList<Int>(); var most = 0; var minutes = 0; val r = java.util.Random(1); var empty = 0
        while (day < 200) { val p = l.plan(30); if (p.isEmpty()) empty++; for (s in p) { seen.merge(s.kind + (lib.docOf[s.id]?.kind ?: ""), 1, Int::plus); minutes += s.minutes; when (s.kind) {
            "review" -> { val d = l.due(); most = maxOf(most, d.size); d.take(30).forEach { l.log("card", it.id, if (r.nextInt(10) == 0) "1" else "3") } }; "doc" -> { assertTrue("${s.id} came before its needs", lib.docOf[s.id]!!.list("needs").all { it in l.done }); if (lib.docOf[s.id]!!.kind == "lesson") strands += lib.docOf[s.id]!!.strand; l.read(s.id) }; "task", "mission" -> l.log("pass", s.id, "1.0"); else -> fail(s.kind) } }
            t += Fsrs.DAY; day++; if (l.done.size == plan.size && l.passed.size == lib.tasks.size + lib.missions.size) break }
        println("everything after $day days, ${minutes / 60} h, $seen, most due at once $most, first strands ${strands.take(30)}"); println("signal " + (1..12).joinToString { "%.2f".format(l.strandSignal(it)) })
        assertEquals(emptyList<String>(), plan.map { it.id } - l.done.keys); assertEquals(lib.tasks.size + lib.missions.size, l.passed.size); assertEquals(0, empty); assertTrue(strands.windowed(8).all { it.toSet().size > 1 }); assertTrue(l.strandSignal(1) > .5) }

    /** Written for tools/check-yaml.mts, which reads them with Covise's own parser and rules. */
    @Test fun exportDesignsForCovise() { val root = System.getProperty("root") ?: "."; val cat = Catalog(File(root, "app/src/main/assets/content/covise.tsv").readText()); val dir = File(root, "build/yaml").apply { mkdirs() }; val out = StringBuilder()
        for (m in lib.missions) for ((k, y) in listOf("starter" to m.starter, "solution" to m.solution)) { val d = Yaml.design(y, cat); File(dir, "${m.id}-$k.yaml").writeText(Yaml.write(d)); out.append("${m.id}-$k\t${Lint.run(Model(d, cat)).map { it.severity + ":" + it.code }.sorted().joinToString(",")}\n") }; File(dir, "app.tsv").writeText(out.toString()) }
}
