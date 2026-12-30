package dev.darkfiber.core

/** Everything the app teaches is plain text in assets/content, in a small line-based format (see docs/CONTENT.md). */
sealed interface Block
data class Para(val text: String) : Block
data class Head(val text: String) : Block
data class Bullets(val items: List<String>, val ordered: Boolean) : Block
data class Note(val kind: String, val text: List<String>) : Block
data class Code(val lang: String, val code: String) : Block
data class Formula(val text: String) : Block
data class Table(val rows: List<List<String>>) : Block
data class SimRef(val name: String, val args: Map<String, String>) : Block
data class TaskRef(val task: String) : Block
data class MissionRef(val mission: String) : Block
/** Opens the canvas: with an empty design to draw on, or with one that is given. */
data class CanvasRef(val id: String, val name: String, val title: String, val run: Boolean, val send: String?, val steps: List<String>, val design: String?) : Block
/** Looks at a design the learner drew, here or on the computer, and says what is still missing. */
data class Drawn(val id: String, val design: String, val rules: List<Pair<String, String>>) : Block

data class Msg(val from: Int, val to: Int, val text: String, val note: String, val lost: Boolean)
/** Messages between actors over time, played one at a time. */
data class Seq(val actors: List<String>, val steps: List<Msg>, val caption: String) : Block

data class ArchNode(val id: String, val type: String, val x: Float, val y: Float, val label: String)
data class ArchFrame(val caption: String, val nodes: List<ArchNode>, val edges: List<Pair<String, String>>)
/** One architecture as it changes, frame by frame. */
data class Arch(val frames: List<ArchFrame>) : Block

/** A block that stops the reader until it is answered. What follows stays hidden, so nobody reads the answer first. */
sealed interface Gate : Block { val id: String }
data class Option(val text: String, val right: Boolean, val why: String)
data class Ask(override val id: String, val q: String, val options: List<Option>, val concept: String?) : Gate { val multi get() = options.count { it.right } > 1 }
/** Options are shown in an order that depends only on the question, so that the place of the right one says nothing. Answers are stored by their place in the file. */
fun order(q: Ask): List<Int> { var h = 1125899906842597L; for (c in q.id + q.q) h = 31 * h + c.code; return q.options.indices.shuffled(kotlin.random.Random(h)) }
fun human(x: Double): String { val a = kotlin.math.abs(x); fun f(v: Double) = if (v >= 100 || v == Math.rint(v)) "%.0f".format(java.util.Locale.ROOT, v) else "%.3g".format(java.util.Locale.ROOT, v).let { if ('.' in it) it.trimEnd('0').trimEnd('.') else it }
    return when { a >= 1e15 -> f(x / 1e15) + " quadrillion"; a >= 1e12 -> f(x / 1e12) + " trillion"; a >= 1e9 -> f(x / 1e9) + " billion"; a >= 1e6 -> f(x / 1e6) + " million"; a >= 10_000 -> "%,.0f".format(java.util.Locale.ROOT, x); a >= .01 || a == 0.0 -> f(x); else -> "%.2g".format(java.util.Locale.ROOT, x) } }
/** Four numbers to choose from: the answer, and three that are off by a mistake people make, such as a factor of ten or a forgotten doubling. Always in rising order. */
fun choices(q: Num): List<Double> { var h = 7L; for (c in q.id + q.q) h = 31 * h + c.code; val r = kotlin.random.Random(h); val a = q.answer; val whole = a == Math.rint(a) && Math.abs(a) < 1e15; val below = r.nextInt(4); val room = kotlin.math.max(1.6, 1 + 3 * q.tol)
    fun side(up: Boolean, n: Int): List<Double> { val f = listOf(2.0, 5.0, 10.0, 25.0, 100.0).map { if (it < room) room else it }; return f.map { if (up) a * it else a / it }.map { if (whole && Math.abs(it) >= 1) Math.rint(it) else it }.filter { Math.abs(it - a) > Math.abs(a) * q.tol * 1.5 && !(whole && Math.abs(it) < 1) && !(q.unit.startsWith("%") && it > 100) }.distinct().take(n) }
    val lo = side(false, below); val hi = side(true, 3 - lo.size); val more = if (lo.size + hi.size < 3) side(false, 3 - hi.size) else lo; return (more + hi + a).distinct().sorted() }
data class Num(override val id: String, val q: String, val answer: Double, val tol: Double, val unit: String, val why: String, val concept: String?) : Gate
data class Write(override val id: String, val prompt: String, val points: List<String>) : Gate
data class Probe(val name: String, val cost: Int, val finding: String, val useful: Boolean)
data class Investigate(override val id: String, val prompt: String, val probes: List<Probe>) : Gate
data class Clarify(override val id: String, val prompt: String, val budget: Int, val probes: List<Probe>) : Gate

data class Card(val id: String, val concept: String, val q: String, val a: String)
data class Doc(val kind: String, val id: String, val meta: Map<String, String>, val blocks: List<Block>, val cards: List<Card>) {
    val title get() = meta["title"] ?: id
    val minutes get() = meta["min"]?.toIntOrNull() ?: 10
    val strand get() = meta["strand"]?.toIntOrNull() ?: 1
    val level get() = meta["level"]?.toIntOrNull() ?: 1
    val gates get() = blocks.filterIsInstance<Gate>()
    fun list(key: String) = meta[key].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
}
data class Concept(val id: String, val strand: Int, val name: String, val text: String, val needs: List<String>, val seconds: String)
data class Source(val key: String, val title: String, val authors: String, val year: Int, val venue: String, val url: String)
data class Task(val id: String, val title: String, val strand: Int, val level: Int, val concept: String, val brief: String, val starter: String, val tests: String, val solution: String, val hints: List<String>)
data class Estimate(val id: String, val title: String, val level: Int, val q: String, val vars: Map<String, List<Double>>, val formula: String, val tol: Double, val unit: String, val why: String)

class ParseError(msg: String) : Exception(msg)

object Parser {
    fun docs(file: String, text: String): List<Doc> = text.split(Regex("(?m)^=== ")).drop(1).map { chunk ->
        val lines = chunk.trimEnd().lines(); val head = lines[0].trim().split(' ', limit = 2)
        if (head.size != 2) throw ParseError("$file: header needs a kind and an id: ${lines[0]}")
        val cut = lines.indexOfFirst { it.trim() == "---" }; if (cut < 0) throw ParseError("$file: ${head[1]} has no --- line")
        val meta = lines.subList(1, cut).filter { ':' in it }.associate { it.substringBefore(':').trim() to it.substringAfter(':').trim() }
        try { body(head[0], head[1], meta, lines.drop(cut + 1)) } catch (e: Exception) { throw ParseError("$file: ${head[1]}: ${e.message}") }
    }

    private fun args(s: String): Map<String, String> = Regex("""(\w+)=("[^"]*"|\S+)""").findAll(s).associate { it.groupValues[1] to it.groupValues[2].trim('"') }

    private fun body(kind: String, id: String, meta: Map<String, String>, lines: List<String>): Doc {
        val out = mutableListOf<Block>(); val cards = mutableListOf<Card>(); var gate = 0; var i = 0
        val para = StringBuilder()
        fun flush() { if (para.isNotBlank()) out += Para(para.toString().trim()); para.clear() }
        while (i < lines.size) {
            val l = lines[i]; val t = l.trim()
            when {
                t.startsWith("::") -> {
                    flush(); val word = t.drop(2).substringBefore(' '); val rest = t.drop(2).substringAfter(' ', "").trim()
                    if (word in setOf("sim", "task", "mission")) {
                        out += when (word) { "sim" -> SimRef(rest.substringBefore(' '), args(rest)); "task" -> TaskRef(rest); else -> MissionRef(rest) }
                    } else {
                        val inner = mutableListOf<String>(); i++
                        while (i < lines.size && lines[i].trim() != "::") inner += lines[i++]
                        if (i >= lines.size) throw ParseError("::$word is never closed")
                        if (word == "card") { cards += card(id, cards.size, rest, inner) } else {
                            val b = block(word, rest, inner, "$id/${gate}"); if (b is Gate) gate++; out += b
                        }
                    }
                }
                t.startsWith("## ") -> { flush(); out += Head(t.drop(3)) }
                t.startsWith("- ") || Regex("""^\d+\. .*""").matches(t) -> {
                    flush(); val ordered = t[0].isDigit(); val items = mutableListOf<String>()
                    while (i < lines.size) { val u = lines[i].trim()
                        if (u.startsWith("- ") && !ordered) items += u.drop(2) else if (ordered && Regex("""^\d+\. .*""").matches(u)) items += u.substringAfter(". ")
                        else if (u.isNotEmpty() && lines[i].startsWith("  ") && items.isNotEmpty()) items[items.size - 1] = items.last() + " " + u else break
                        i++ }
                    out += Bullets(items, ordered); continue
                }
                t.isEmpty() -> flush()
                else -> { if (para.isNotEmpty()) para.append(' '); para.append(t) }
            }
            i++
        }
        flush()
        return Doc(kind, id, meta, out, cards)
    }

    private val AT = Regex("""-?[\d.]+,-?[\d.]+""")
    private fun card(doc: String, n: Int, concept: String, inner: List<String>): Card {
        val cut = inner.indexOfFirst { it.startsWith("= ") }; if (cut < 1) throw ParseError("card needs a question and a line starting with '= '")
        return Card("$doc#$n", concept, join(inner.take(cut)), join(listOf(inner[cut].drop(2)) + inner.drop(cut + 1)))
    }
    private fun join(l: List<String>) = l.joinToString(" ") { it.trim() }.trim()

    private fun block(word: String, rest: String, inner: List<String>, id: String): Block = when (word) {
        "ask" -> {
            val q = mutableListOf<String>(); val opts = mutableListOf<Option>()
            for (l in inner) { val t = l.trim()
                if (t.startsWith("+ ") || t.startsWith("- ")) { if ("::" !in t) throw ParseError("option without a reason: $t"); opts += Option(t.drop(2).substringBefore("::").trim(), t[0] == '+', t.substringAfter("::").trim()) }
                else if (t.isNotEmpty()) q += t }
            if (opts.none { it.right } || opts.size < 2) throw ParseError("ask needs a right option and at least two options: ${q.firstOrNull()}")
            Ask(id, q.joinToString(" "), opts, rest.ifEmpty { null })
        }
        "num" -> {
            val a = args(rest); val cut = inner.indexOfFirst { it.startsWith("= ") }; if (cut < 1) throw ParseError("num needs '= answer'")
            Num(id, join(inner.take(cut)), inner[cut].drop(2).trim().toDouble(), a["tol"]?.toDouble() ?: 0.1, a["unit"].orEmpty(), join(inner.drop(cut + 1)), a["concept"])
        }
        "write" -> Write(id, join(inner.takeWhile { !it.startsWith("- ") }), inner.filter { it.startsWith("- ") }.map { it.drop(2) }.ifEmpty { throw ParseError("write needs points") })
        "investigate", "clarify" -> {
            val probes = inner.filter { it.startsWith("- ") || it.startsWith("+ ") }.map { l -> val p = l.drop(2).split("::").map { it.trim() }; if (p.size != 3) throw ParseError("probe needs name :: cost :: finding: $l"); Probe(p[0], p[1].toInt(), p[2], l[0] == '+') }
            val prompt = join(inner.takeWhile { !it.startsWith("- ") && !it.startsWith("+ ") })
            if (word == "investigate") Investigate(id, prompt, probes) else Clarify(id, prompt, rest.toIntOrNull() ?: 4, probes)
        }
        "canvas" -> { val a = args(rest); val cut = inner.indexOfFirst { it.trim() == "yaml" }.let { if (it < 0) inner.size else it }; CanvasRef(a["id"] ?: throw ParseError("canvas needs an id"), a["name"] ?: a.getValue("id"), a["title"] ?: "Open the canvas", a["run"] == "1", a["send"], inner.take(cut).filter { it.startsWith("- ") }.map { it.drop(2).trim() }, if (cut < inner.size) inner.drop(cut + 1).joinToString("\n") + "\n" else null) }
        "check" -> Drawn(id, rest, inner.filter { it.isNotBlank() }.map { l -> l.substringBefore("::").trim() to l.substringAfter("::").trim() })
        "note" -> Note(rest, inner.joinToString("\n").split(Regex("\n\\s*\n")).map { it.replace('\n', ' ').trim() }.filter { it.isNotEmpty() })
        "code" -> Code(rest.ifEmpty { "text" }, inner.joinToString("\n").trimEnd())
        "run" -> Code("run", inner.joinToString("\n").trimEnd())
        "math" -> Formula(inner.joinToString("\n").trimEnd())
        "table" -> Table(inner.filter { it.isNotBlank() }.map { r -> r.split('|').map { it.trim() } }).also { t -> if (t.rows.any { it.size != t.rows[0].size }) throw ParseError("table rows differ in width: ${t.rows[0]}") }
        "seq" -> {
            val actors = rest.split(',').map { it.trim() }; val steps = mutableListOf<Msg>(); var caption = ""
            for (l in inner) { val t = l.trim(); if (t.isEmpty()) continue; if (t.startsWith("# ")) { caption = t.drop(2); continue }
                val m = Regex("""^(.+?)\s*(-x|->)\s*(.+?):\s*(.*)$""").find(t) ?: throw ParseError("bad seq line: $t"); val (a, arrow, b, text) = m.destructured
                val f = actors.indexOf(a.trim()); val g = actors.indexOf(b.trim()); if (f < 0 || g < 0) throw ParseError("unknown actor in: $t")
                steps += Msg(f, g, text.substringBefore("|").trim(), text.substringAfter("|", "").trim(), arrow == "-x") }
            Seq(actors, steps, caption)
        }
        "arch" -> Arch(inner.joinToString("\n").split(Regex("(?m)^# ")).drop(1).map { f ->
            val ls = f.lines(); val nodes = mutableListOf<ArchNode>(); val edges = mutableListOf<Pair<String, String>>()
            for (l in ls.drop(1)) { val t = l.trim(); if (t.isEmpty()) continue
                if ("->" in t) { val p = t.split("->").map { it.trim() }; for (k in 0 until p.size - 1) edges += p[k] to p[k + 1] }
                else { val p = t.split(Regex("\\s+")); val at = p.indexOfFirst { AT.matches(it) }; if (at < 2) throw ParseError("arch node needs id type x,y label: $t"); nodes += ArchNode(p[0], p[1], p[at].substringBefore(',').toFloat(), p[at].substringAfter(',').toFloat(), (p.subList(2, at) + p.drop(at + 1)).joinToString(" ").ifEmpty { p[0] }) } }
            edges.forEach { (a, b) -> if (nodes.none { it.id == a } || nodes.none { it.id == b }) throw ParseError("arch edge $a -> $b has no node") }
            ArchFrame(ls[0].trim(), nodes, edges) })
        else -> throw ParseError("unknown block ::$word")
    }

    fun concepts(text: String) = text.lines().filter { it.isNotBlank() && !it.startsWith("#") }.map { l ->
        val p = l.split('|').map { it.trim() }; if (p.size != 6) throw ParseError("concept needs 6 fields: $l")
        Concept(p[0], p[1].toInt(), p[2], p[5], p[3].split(',').map { it.trim() }.filter { it.isNotEmpty() }, p[4]) }
    fun sources(text: String) = text.lines().filter { it.isNotBlank() }.map { l -> val p = l.split('\t'); Source(p[0], p[1], p[2], p[3].toInt(), p[4], p[5]) }

    /** Tasks use named sections: [brief] [starter] [tests] [solution] [hint]. */
    fun tasks(file: String, text: String) = text.split(Regex("(?m)^=== task ")).drop(1).map { chunk ->
        val lines = chunk.trimEnd().lines(); val id = lines[0].trim(); val meta = mutableMapOf<String, String>(); val sec = linkedMapOf<String, MutableList<String>>(); val hints = mutableListOf<String>(); var cur: MutableList<String>? = null
        for (l in lines.drop(1)) { val m = Regex("""^\[(\w+)]\s*(.*)$""").find(l)
            if (m != null && m.groupValues[1] in setOf("brief", "starter", "tests", "solution", "hint")) { if (m.groupValues[1] == "hint") { hints += m.groupValues[2]; cur = null } else cur = sec.getOrPut(m.groupValues[1]) { mutableListOf() } }
            else if (cur != null) cur.add(l) else if (':' in l) meta[l.substringBefore(':').trim()] = l.substringAfter(':').trim() }
        fun s(k: String) = sec[k]?.joinToString("\n")?.trim('\n') ?: throw ParseError("$file: task $id has no [$k]")
        Task(id, meta["title"] ?: throw ParseError("$file: task $id has no title"), meta["strand"]!!.toInt(), meta["level"]!!.toInt(), meta["concept"]!!, s("brief"), s("starter"), s("tests"), s("solution"), hints) }

    fun estimates(text: String) = text.split(Regex("(?m)^=== estimate ")).drop(1).map { chunk ->
        val lines = chunk.trimEnd().lines(); val m = lines.drop(1).filter { ':' in it }.associate { it.substringBefore(':').trim() to it.substringAfter(':').trim() }
        val vars = m.filterKeys { it.startsWith("$") }.map { (k, v) -> k.drop(1) to v.split(',').map { it.trim().toDouble() } }.toMap()
        Estimate(lines[0].trim(), m["title"]!!, m["level"]!!.toInt(), m["q"]!!, vars, m["answer"]!!, m["tol"]?.toDouble() ?: 0.15, m["unit"].orEmpty(), m["why"]!!) }
}

/** All content, read once. [read] returns a file's text, or null. */
/** Everything in a block that a person reads as prose. */
fun Block.texts(): List<String> = when (this) { is Para -> listOf(text); is Head -> listOf(text); is Bullets -> items; is Note -> text; is Table -> rows.flatten(); is Seq -> steps.flatMap { listOf(it.text, it.note) } + caption; is Arch -> frames.map { it.caption }
        is Ask -> listOf(q) + options.flatMap { listOf(it.text, it.why) }; is Num -> listOf(q, why); is Write -> points + prompt; is Investigate -> probes.flatMap { listOf(it.name, it.finding) } + prompt; is Clarify -> probes.flatMap { listOf(it.name, it.finding) } + prompt; is CanvasRef -> steps + title; is Drawn -> rules.map { it.second }; else -> emptyList() }

class Library(private val read: (String) -> String?) {
    private fun need(f: String) = read(f) ?: throw ParseError("missing content file $f")
    val concepts: List<Concept> = Parser.concepts(need("concepts.txt"))
    val sources: Map<String, Source> = Parser.sources(need("sources.tsv")).associateBy { it.key }
    private val all: List<Doc> = need("index.txt").lines().filter { it.isNotBlank() }.flatMap { Parser.docs(it, need(it)) }
    val lessons = all.filter { it.kind == "lesson" }
    val papers = all.filter { it.kind == "paper" }
    val cases = all.filter { it.kind == "case" }
    val incidents = all.filter { it.kind == "incident" }
    val interviews = all.filter { it.kind == "interview" }
    /** Pages of the handbook: one for each block, and one for each thing Covise does. */
    val nodes = all.filter { it.kind == "node" }
    val guides = all.filter { it.kind == "guide" }
    val projects = all.filter { it.kind == "project" }
    val links = need("links.tsv")
    val missions = Mission.parse(need("missions.txt"))
    val tasks = Parser.tasks("tasks", need("tasks.txt"))
    val estimates = Parser.estimates(need("estimates.txt"))
    val conceptOf = concepts.associateBy { it.id }
    val docOf = all.associateBy { it.id }
    val taskOf = tasks.associateBy { it.id }
    val missionOf = missions.associateBy { it.id }
    val cards = all.flatMap { it.cards }
    val cardsOf = cards.groupBy { it.concept }
    val lessonOfConcept: Map<String, Doc> = lessons.flatMap { l -> l.list("teaches").map { it to l } }.toMap()
    fun strandLessons(n: Int) = lessons.filter { it.strand == n }
    /** Lessons that must come first: those that teach what this one's concepts build on, plus any named outright. */
    val lessonNeeds: Map<String, Set<String>> = lessons.associate { l -> l.id to (l.list("teaches").flatMap { conceptOf[it]?.needs.orEmpty() }.mapNotNull { lessonOfConcept[it]?.id } + l.list("needs")).filter { it != l.id }.toSet() }
    val docs get() = all
}
