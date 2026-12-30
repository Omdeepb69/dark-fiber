package dev.darkfiber.core

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.Executors

/** Every piece of content parses, every reference leads somewhere, and every piece of code does what the text says. */
class ContentTest {
    private val root = System.getProperty("root") ?: "."
    private val dir = File(root, "app/src/main/assets/content")
    private val lib by lazy { Library { f -> File(dir, f).takeIf { it.exists() }?.readText() } }
    private val sims = Regex("\"(\\w+)\" to Sim").findAll(File(root, "app/src/main/java/dev/darkfiber/ui/Sims.kt").readText()).map { it.groupValues[1] }.toSet()
    private fun none(bad: List<String>) = assertTrue("${bad.size} problems:\n" + bad.joinToString("\n"), bad.isEmpty())

    @Test fun size() { println("${lib.concepts.size} concepts, ${lib.lessons.size} lessons, ${lib.papers.size} papers, ${lib.cases.size} cases, ${lib.incidents.size} incidents, ${lib.interviews.size} interviews, ${lib.tasks.size} tasks, ${lib.missions.size} missions, ${lib.estimates.size} estimates, ${lib.cards.size} cards, ${lib.docs.sumOf { it.gates.size }} gates, ${lib.docs.sumOf { it.minutes } / 60} h"); assertTrue(lib.cards.size > 300) }

    @Test fun everyReferenceLeadsSomewhere() { val bad = ArrayList<String>(); val ids = lib.docs.map { it.id }; ids.groupBy { it }.filter { it.value.size > 1 }.keys.forEach { bad += "duplicate id $it" }
        val kinds = setOf("principle", "heuristic", "debate", "covise", "warning", "desk", "idea", "assumption", "today", "limit"); val usedSrc = HashSet<String>()
        fun text(at: String, s: String) { val plain = s.replace(Regex("`[^`]*`"), ""); for (m in Regex("""\{(\w+)\}""").findAll(plain)) if (m.groupValues[1] !in lib.sources) bad += "$at: unknown source ${m.value}" else usedSrc += m.groupValues[1]
            for (m in Regex("""\[([^\]]+)]\(([^)]+)\)""").findAll(plain)) { val t = m.groupValues[2]; val ok = when { t.startsWith("doc:") -> t.drop(4) in lib.docOf; t.startsWith("sim:") -> t.drop(4) in sims; t.startsWith("mission:") -> t.drop(8) in lib.missionOf; t.startsWith("task:") -> t.drop(5) in lib.taskOf; else -> t in lib.conceptOf }; if (!ok) bad += "$at: link to nothing: ${m.value}" }
            if (Regex("""\*\*""").findAll(plain).count() % 2 != 0) bad += "$at: unbalanced ** in: $plain"; if (Regex("[—–] ").containsMatchIn(plain)) bad += "$at: dash in: ${plain.take(60)}" }
        for (d in lib.docs) { val at = d.id; for (k in listOf("title", "strand", "min", "goal")) if (d.meta[k].isNullOrEmpty()) bad += "$at: no $k"
            for (n in d.list("needs")) if (lib.docOf[n]?.kind != "lesson") bad += "$at needs $n, which is no lesson"; for (n in d.list("teaches")) if (n !in lib.conceptOf) bad += "$at teaches unknown $n"; for (n in d.list("from")) if (lib.docOf[n]?.kind != "paper") bad += "$at from $n"
            if (d.kind == "paper" && d.meta["source"] !in lib.sources) bad += "$at: source ${d.meta["source"]}"; if (d.kind == "paper") usedSrc += d.meta["source"]!!; if (d.gates.isEmpty()) bad += "$at: nothing to answer"; if (d.kind != "interview" && d.cards.isEmpty()) bad += "$at: no cards"
            for (c in d.cards) { if (c.concept !in lib.conceptOf) bad += "$at: card for unknown ${c.concept}"; text(at, c.q); text(at, c.a) }
            for (b in d.blocks) { b.texts().forEach { text(at, it) }; when (b) { is Ask -> if (b.concept != null && b.concept !in lib.conceptOf) bad += "$at: ask for unknown ${b.concept}"; is Num -> { if (b.concept != null && b.concept != "estimation" && b.concept !in lib.conceptOf) bad += "$at: num for unknown ${b.concept}" }
                is SimRef -> if (b.name !in sims) bad += "$at: no sim ${b.name}"; is TaskRef -> if (b.task !in lib.taskOf) bad += "$at: no task ${b.task}"; is MissionRef -> if (b.mission !in lib.missionOf) bad += "$at: no mission ${b.mission}"; is Note -> if (b.kind !in kinds) bad += "$at: note ${b.kind}"
                is Clarify -> { if (b.probes.count { it.useful } < b.budget) bad += "$at: fewer useful questions than the budget" }; is Investigate -> if (b.probes.none { it.useful }) bad += "$at: nothing useful to look at"; is Arch -> if (b.frames.isEmpty()) bad += "$at: empty arch"; else -> {} } } }
        for (t in lib.tasks) { if (t.concept !in lib.conceptOf) bad += "task ${t.id}: concept ${t.concept}"; text("task ${t.id}", t.brief.replace(Regex("(?s)```.*?```"), "")) }; for (m in lib.missions) if (m.concept !in lib.conceptOf) bad += "mission ${m.id}: concept ${m.concept}"
        for (c in lib.concepts) { if (c.id !in lib.lessonOfConcept) bad += "nobody teaches ${c.id}"; if (lib.cardsOf[c.id].isNullOrEmpty()) bad += "no card for ${c.id}" }; println("unused sources: ${lib.sources.keys - usedSrc}")
        for (s in sims) if (lib.lessons.none { d -> d.blocks.any { it is SimRef && it.name == s } }) bad += "sim $s is in no lesson"
        println("tasks linked from no lesson: ${lib.tasks.map { it.id }.filter { t -> lib.docs.none { d -> d.blocks.any { it is TaskRef && it.task == t } } }}"); println("missions linked from none: ${lib.missions.map { it.id }.filter { t -> lib.docs.none { d -> d.blocks.any { it is MissionRef && it.mission == t } } }}"); none(bad) }

    @Test fun lessonsCanBeTakenInOrder() { val done = LinkedHashSet<String>(); while (true) { val nx = lib.lessons.filter { it.id !in done && lib.lessonNeeds[it.id]!!.all { n -> n in done } }; if (nx.isEmpty()) break; done += nx.map { it.id } }
        none(lib.lessons.filter { it.id !in done }.map { "${it.id} waits for ever for ${lib.lessonNeeds[it.id]!! - done}" }) }

    /** Someone who always takes the longest option, or always the same place, must not do much better than chance. */
    @Test fun theShapeOfAnOptionSaysNothing() { val one = lib.docs.flatMap { it.gates }.filterIsInstance<Ask>().filter { q -> q.options.count { it.right } == 1 }; val longest = one.count { q -> q.options.maxBy { it.text.length }.right }; val chance = one.sumOf { 1.0 / it.options.size }
        val place = (0..2).map { p -> one.count { q -> q.options[order(q)[p]].right } }; println("${one.size} single questions: right is the longest in $longest (chance ${chance.toInt()}), shown first/second/third in $place"); assertTrue(longest < chance * 1.35); assertTrue(place.all { it < one.size * .42 }) }

    /** Exactly one of the four numbers is right, and it is not always in the same place. */
    @Test fun numbersCanBeChosen() { val place = IntArray(4); for (q in lib.docs.flatMap { it.gates }.filterIsInstance<Num>()) { val c = choices(q); assertEquals("${q.id} ${q.answer}: $c", 4, c.size); val ok = c.filter { Math.abs(it - q.answer) <= Math.abs(q.answer) * q.tol + 1e-9 }; assertEquals("${q.id} ${q.answer}: $c", 1, ok.size); assertEquals("${q.id} looks the same twice: $c", 4, c.map { human(it) }.toSet().size); place[c.indexOf(ok[0])]++ }; println("the right number stands at ${place.toList()}"); assertTrue(place.all { it > place.sum() * .1 }) }

    @Test fun codeInTheTextRuns() { val bad = ArrayList<String>(); var n = 0; for (d in lib.docs) for (b in d.blocks) if (b is Code && b.lang == "run") { n++; val r = Py.run(b.code); if (r.error != null || r.out.isBlank()) bad += "${d.id}: ${r.error}\n${b.code.take(200)}" }; println("$n runnable blocks"); none(bad) }

    @Test fun tasksCanBeSolvedAndAreNotSolvedYet() { val pool = Executors.newFixedThreadPool(3); val bad = lib.tasks.map { t -> pool.submit<List<String>> { val o = ArrayList<String>(); val s = Py.run(t.solution, t.tests); if (!s.passed) o += "${t.id}: solution fails: ${s.error} ${s.checks.filter { !it.ok }}"; val b = Py.run(t.starter, t.tests); if (b.passed) o += "${t.id}: starter passes"; if (t.hints.isEmpty()) o += "${t.id}: no hint"; o } }.flatMap { it.get() }; pool.shutdown(); none(bad) }

    @Test fun estimatesHaveAnswers() { val bad = ArrayList<String>(); for (e in lib.estimates) { for (m in Regex("""\$(\w+)""").findAll(e.q + e.why)) if (m.groupValues[1] !in e.vars) bad += "${e.id}: $${m.groupValues[1]}"; for (k in e.vars.keys) if ("\$$k" !in e.q) bad += "${e.id}: $k is not in the question"
        fun all(ks: List<String>, v: Map<String, Double>) { if (ks.isEmpty()) { val a = Py.eval(e.formula, v); if (!(a > 0) || a.isInfinite()) bad += "${e.id} $v = $a" } else e.vars[ks[0]]!!.forEach { all(ks.drop(1), v + (ks[0] to it)) } }; all(e.vars.keys.toList(), emptyMap()) }; none(bad) }
}
