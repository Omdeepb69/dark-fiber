package dev.darkfiber.core

import kotlin.math.exp
import kotlin.math.pow

/** Spaced repetition: the published FSRS-4.5 formulas and default weights. A card returns when you are about 90% likely to still know it. */
object Fsrs {
    const val DAY = 86_400_000L
    private val w = doubleArrayOf(0.4872, 1.4003, 3.7145, 13.8206, 5.1618, 1.2298, 0.8975, 0.031, 1.6474, 0.1367, 1.0461, 2.1072, 0.0793, 0.3246, 1.587, 0.2272, 2.8755)
    data class State(val s: Double, val d: Double, val last: Long, val reps: Int, val lapses: Int) { val due get() = last + (s * DAY).toLong().coerceAtLeast(10 * 60_000L) }
    fun recall(st: State, now: Long) = (1 + 19.0 / 81 * ((now - st.last).coerceAtLeast(0).toDouble() / DAY) / st.s).pow(-0.5)
    private fun d0(g: Int) = (w[4] - (g - 3) * w[5]).coerceIn(1.0, 10.0)
    /** [g]: 1 forgot, 2 hard, 3 good, 4 easy. */
    fun next(old: State?, g: Int, now: Long): State { if (old == null) return State(w[g - 1], d0(g), now, 1, if (g == 1) 1 else 0)
        val r = recall(old, now); val d = (w[7] * d0(3) + (1 - w[7]) * (old.d - w[6] * (g - 3))).coerceIn(1.0, 10.0)
        val s = if (g == 1) minOf(old.s, w[11] * old.d.pow(-w[12]) * ((old.s + 1).pow(w[13]) - 1) * exp(w[14] * (1 - r))) else old.s * (1 + exp(w[8]) * (11 - old.d) * old.s.pow(-w[9]) * (exp(w[10] * (1 - r)) - 1) * (if (g == 2) w[15] else if (g == 4) w[16] else 1.0))
        return State(s.coerceIn(.01, 3650.0), d, now, old.reps + 1, old.lapses + if (g == 1) 1 else 0) }
}

enum class Facet(val label: String, val verb: String) { Recall("Recall", "remember it"), Reason("Reason", "decide with it"), Build("Build", "write it"), Operate("Operate", "run it under failure") }

/** Everything known about the learner is one append-only log. State is what you get by replaying it, as in the systems this app teaches. */
class Learner(val lib: Library, private val append: (String) -> Unit, private val clock: () -> Long = System::currentTimeMillis) {
    private class Skill(var score: Double, var n: Int, var last: Long)
    private val cards = HashMap<String, Fsrs.State>(); private val skills = HashMap<Pair<String, Facet>, Skill>()
    val answers = HashMap<String, String>(); val done = LinkedHashMap<String, Long>(); val passed = LinkedHashMap<String, Long>(); val tries = HashMap<String, Int>(); val settings = HashMap<String, String>(); val days = java.util.TreeSet<Long>()
    val history = ArrayList<Pair<Long, String>>()
    var version = 0; private set
    val now get() = clock()

    fun load(lines: Sequence<String>) { for (l in lines) { val p = l.split('\t'); if (p.size >= 4) p[0].toLongOrNull()?.let { try { apply(it, p[1], p[2], p[3], p.getOrElse(4) { "" }) } catch (_: Exception) { /* a torn last line after a crash is dropped, like in any log */ } } }; version++ }
    fun log(kind: String, id: String, value: String, extra: String = "") { val t = clock(); fun c(s: String) = s.replace('\t', ' ').replace("\n", "\\n")
        append("$t\t$kind\t${c(id)}\t${c(value)}\t${c(extra)}"); apply(t, kind, id, value, extra); version++ }

    private fun apply(t: Long, kind: String, id: String, v: String, x: String) {
        if (kind != "set") { days.add((t + java.util.TimeZone.getDefault().getOffset(t)) / Fsrs.DAY); history += t to kind }
        when (kind) {
            "card" -> cards[id] = Fsrs.next(cards[id], v.toInt(), t)
            "gate" -> { val c = x.substringBefore('|'); if (id !in answers) conceptsOf(c).forEach { skill(it, if (x.endsWith("|op")) Facet.Operate else Facet.Reason, v.toDouble(), t) }; answers[id] = x.substringAfter('|').removeSuffix("|op") }
            "ungate" -> answers.keys.removeAll { it.startsWith("$id/") }
            "done" -> { done[id] = t }
            "undone" -> done.remove(id)
            "try" -> { tries.merge(id, 1, Int::plus); if (v == "0") lib.taskOf[id]?.let { skill(it.concept, Facet.Build, .25, t) } ?: lib.missionOf[id]?.let { skill(it.concept, Facet.Operate, .3, t) } }
            "pass" -> { val first = id !in passed; passed[id] = t; val help = v.toDouble(); lib.taskOf[id]?.let { skill(it.concept, Facet.Build, help, t) }; lib.missionOf[id]?.let { skill(it.concept, Facet.Operate, help, t) }; if (first) tries.putIfAbsent(id, 1) }
            "est" -> skill("estimation", Facet.Build, v.toDouble(), t)
            "known" -> { done.putIfAbsent(id, t); lib.docOf[id]?.list("teaches")?.forEach { skill(it, Facet.Reason, .7, t) } }
            "set" -> settings[id] = v
        }
    }
    private fun conceptsOf(c: String) = c.split(',').map { it.trim() }.filter { it in lib.conceptOf }
    private fun skill(c: String, f: Facet, v: Double, t: Long) { val s = skills[c to f]; if (s == null) skills[c to f] = Skill(v, 1, t) else { s.score = s.score * .55 + v * .45; s.n++; s.last = t } }

    // ---- cards
    /** A card joins the rotation once its lesson, paper or case is finished. */
    fun active(c: Card) = c.id.substringBefore('#') in done
    fun state(c: Card) = cards[c.id]
    fun due(limit: Int = 200): List<Card> { val t = now; val act = lib.cards.filter(::active)
        val seen = act.filter { cards[it.id] != null && cards[it.id]!!.due <= t }.sortedBy { Fsrs.recall(cards[it.id]!!, t) }; val fresh = act.filter { cards[it.id] == null }
        // Neighbouring cards from different strands, so that each one has to be recognised first.
        return mix((seen + fresh).take(limit)) }
    private fun mix(l: List<Card>): List<Card> { val g = l.groupBy { lib.conceptOf[it.concept]?.strand ?: 0 }.values.map { ArrayDeque(it) }; val o = ArrayList<Card>(l.size); while (o.size < l.size) for (d in g) d.removeFirstOrNull()?.let { o += it }; return o }

    // ---- signal
    private fun half(n: Int) = 18.0 * 1.9.pow((n - 1).coerceAtMost(6))
    fun facet(c: String, f: Facet): Double? { val t = now
        if (f == Facet.Recall) { val l = lib.cardsOf[c].orEmpty(); if (l.isEmpty()) return null; return l.sumOf { k -> cards[k.id]?.let { Fsrs.recall(it, t) * minOf(1.0, .55 + it.s / 40) } ?: 0.0 } / l.size }
        val has = when (f) { Facet.Build -> c in buildable; Facet.Operate -> c in operable; else -> true }; val s = skills[c to f] ?: return if (has) 0.0 else null
        return s.score * .5.pow((t - s.last).toDouble() / Fsrs.DAY / half(s.n)) }
    val buildable = lib.tasks.map { it.concept }.toSet() + "estimation"; val operable = lib.missions.map { it.concept }.toSet()
    /** 0 is dark, 1 is fully lit. */
    fun signal(c: String): Double { var a = 0.0; var w = 0.0; for (f in Facet.entries) { val v = facet(c, f) ?: continue; val k = when (f) { Facet.Recall -> .35; Facet.Reason -> .3; else -> .35 }; a += v * k; w += k }; return if (w == 0.0) 0.0 else a / w }
    fun strandSignal(n: Int): Double { val l = lib.concepts.filter { it.strand == n }; return if (l.isEmpty()) 0.0 else l.sumOf { signal(it.id) } / l.size }
    fun weakest(k: Int): List<Concept> = lib.concepts.filter { c -> lib.lessonOfConcept[c.id]?.id in done }.sortedBy { signal(it.id) }.take(k)

    // ---- what next
    fun ready(d: Doc) = lib.lessonNeeds[d.id].orEmpty().all { it in done }
    private val unlocks: Map<String, Int> by lazy { val nx = HashMap<String, MutableSet<String>>(); lib.lessonNeeds.forEach { (l, ns) -> ns.forEach { nx.getOrPut(it) { HashSet() } += l } }; lib.lessons.associate { l -> val s = HashSet<String>(); val q = ArrayDeque(listOf(l.id)); while (q.isNotEmpty()) for (x in nx[q.removeFirst()].orEmpty()) if (s.add(x)) q += x; l.id to s.size } }
    fun unlocks(id: String) = unlocks[id] ?: 0
    fun nextLessons(): List<Doc> { val cur = done.keys.lastOrNull { lib.docOf[it]?.kind == "lesson" }?.let { lib.docOf[it]!!.strand } ?: 1
        val run = done.keys.mapNotNull { lib.docOf[it] }.filter { it.kind == "lesson" }.takeLast(3); val stuck = run.size == 3 && run.all { it.strand == cur }
        return lib.lessons.filter { it.id !in done && ready(it) }.sortedByDescending { l -> val k = lib.strandLessons(l.strand).indexOf(l); (unlocks(l.id) + 3.0) / l.minutes - k * .12 - l.strand * .55 + (if (l.strand == cur && !stuck) .9 else 0.0) + (if (answers.keys.any { it.startsWith(l.id + "/") }) 5 else 0) } }

    data class Step(val kind: String, val id: String, val title: String, val minutes: Int, val why: String)
    /** One sitting: recall first, then the idea that unlocks the most, then practice on something older and weaker. */
    fun plan(minutes: Int): List<Step> { val o = ArrayList<Step>(); var left = minutes; val due = due()
        if (due.isNotEmpty()) { val n = minOf(due.size, maxOf(5, minutes)); val m = maxOf(1, n * 25 / 60); o += Step("review", "", "$n question${if (n == 1) "" else "s"} from memory", m, "You are about to forget these. Answering now is worth more than rereading."); left -= m }
        val next = nextLessons().firstOrNull(); if (next != null) { val u = unlocks(next.id); o += Step("doc", next.id, next.title, next.minutes, when { answers.keys.any { it.startsWith(next.id + "/") } -> "You started this one."; u > 1 -> "$u later lessons build on it."; else -> next.meta["goal"] ?: "Next in its strand." }); left -= next.minutes }
        val weak = weakest(lib.concepts.size); val doneC = weak.map { it.id }.toSet()
        val mission = lib.missions.filter { it.concept in doneC && it.id !in passed }.minByOrNull { it.level * 2 + signal(it.concept) }; val task = lib.tasks.filter { it.concept in doneC && it.id !in passed }.minByOrNull { it.level * 2 + signal(it.concept) }
        val lastPractice = passed.keys.lastOrNull(); val pick = listOfNotNull(mission?.let { Step("mission", it.id, it.title, 10, "Keep a system alive with ${lib.conceptOf[it.concept]?.name?.lowercase()}.") }, task?.let { Step("task", it.id, it.title, 12, "${lib.conceptOf[it.concept]?.name}, written by you. The quickest way to find what you only half know.") }).let { l -> if (l.size == 2 && lastPractice in lib.missionOf) l.reversed() else l }.firstOrNull()
        val kinds = listOf("incident", "paper", "case", "interview"); val last = done.keys.lastOrNull { lib.docOf[it]?.kind in kinds }?.let { kinds.indexOf(lib.docOf[it]!!.kind) } ?: -1 // a different kind each time
        val extra = (lib.incidents + lib.papers + lib.cases + lib.interviews).filter { d -> d.id !in done && d.list("needs").all { it in done } && d.list("needs").isNotEmpty() }.minByOrNull { (kinds.indexOf(it.kind) - last - 1 + 4) % 4 * 1000 + it.level * 20 + it.strand }
        // Practice and reading take turns, so that neither waits until the other has run out.
        val turn = extra != null && done.keys.count { lib.docOf[it]?.kind in kinds } < passed.size; fun practise() { if (pick != null && left >= 6) { o += pick; left -= pick.minutes } }
        if (!turn) practise()
        if (extra != null && left >= 6) { left -= extra.minutes; o += Step("doc", extra.id, extra.title, extra.minutes, when (extra.kind) { "paper" -> "You know enough now to read this paper."; "incident" -> "A real outage that turned on what you just learned."; "interview" -> "You have what this question needs. Say it aloud."; else -> "Decide it yourself first, then see what they did." }) }
        if (turn) practise()
        // Time left over goes to what the first lesson opens up.
        val ahead = done.keys + o.mapNotNull { s -> s.id.takeIf { s.kind == "doc" } }; val then = ahead.toMutableSet(); var cur = next?.strand ?: 0
        while (left >= 7) { val l = lib.lessons.filter { it.id !in then && lib.lessonNeeds[it.id].orEmpty().all { n -> n in then } && it.minutes <= left + 2 }.maxByOrNull { unlocks(it.id) / 20.0 - kotlin.math.abs(it.strand - cur) * .6 } ?: break; o += Step("doc", l.id, l.title, l.minutes, l.meta["goal"] ?: "Next in its strand."); then += l.id; left -= l.minutes; cur = l.strand }
        return o }
    fun streak(): Int { val today = (now + java.util.TimeZone.getDefault().getOffset(now)) / Fsrs.DAY; var d = if (today in days) today else today - 1; var n = 0; while (d in days) { n++; d-- }; return n }
}
