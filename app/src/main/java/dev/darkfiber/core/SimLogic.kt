package dev.darkfiber.core

import java.util.Random
import kotlin.math.*

/** The machinery behind the experiments, kept free of drawing so that it can be tested. */

// ---- storage
/** A B-tree with at most [cap] keys in a node. */
class BTree(val cap: Int) {
    class Node(val keys: MutableList<Int> = ArrayList(), val kids: MutableList<Node> = ArrayList()) { val leaf get() = kids.isEmpty() }
    var root = Node(); private set; var splits = 0; private set; var size = 0; private set
    fun insert(k: Int): Boolean { if (path(k).last().keys.contains(k)) return false; val up = put(root, k); if (up != null) { root = Node(mutableListOf(up.first), mutableListOf(root, up.second)) }; size++; return true }
    private fun put(n: Node, k: Int): Pair<Int, Node>? { val i = n.keys.count { it < k }
        if (n.leaf) n.keys.add(i, k) else put(n.kids[i], k)?.let { (m, r) -> n.keys.add(i, m); n.kids.add(i + 1, r) }
        if (n.keys.size <= cap) return null; splits++; val mid = n.keys.size / 2; val up = n.keys[mid]; val r = Node(n.keys.subList(mid + 1, n.keys.size).toMutableList(), if (n.leaf) ArrayList() else n.kids.subList(mid + 1, n.kids.size).toMutableList())
        while (n.keys.size > mid) n.keys.removeAt(n.keys.size - 1); if (!n.leaf) while (n.kids.size > mid + 1) n.kids.removeAt(n.kids.size - 1); return up to r }
    /** The nodes read while looking for [k]. */
    fun path(k: Int): List<Node> { val out = ArrayList<Node>(); var n = root; while (true) { out += n; if (n.leaf || k in n.keys) return out; n = n.kids[n.keys.count { it < k }] } }
    fun levels(): List<List<Node>> { val out = ArrayList<List<Node>>(); var l = listOf(root); while (l.isNotEmpty()) { out += l; l = l.flatMap { it.kids } }; return out }
}

/** A toy LSM tree. Tables hold sorted keys with a version; [leveled] merges into one run per level, otherwise runs pile up until there are [fan]. */
class Lsm(val mem: Int = 4, val fan: Int = 3, val leveled: Boolean = true) {
    val memtable = java.util.TreeMap<Int, Int>(); val levels = ArrayList<MutableList<java.util.TreeMap<Int, Int>>>(); var user = 0; private set; var disk = 0; private set; private var ver = 0
    fun put(k: Int) { memtable[k] = ++ver; user++; if (memtable.size >= mem) flush() }
    private fun level(i: Int): MutableList<java.util.TreeMap<Int, Int>> { while (levels.size <= i) levels += ArrayList<java.util.TreeMap<Int, Int>>(); return levels[i] }
    private fun flush() { level(0).add(0, java.util.TreeMap(memtable)); disk += memtable.size; memtable.clear(); compact(0) }
    private fun compact(i: Int) { val l = level(i); val full = if (i == 0 || !leveled) l.size >= fan else l.isNotEmpty() && l[0].size > mem * fan.toDouble().pow(i).toInt(); if (!full) return
        val nx = level(i + 1); val m = java.util.TreeMap<Int, Int>(); if (leveled) nx.asReversed().forEach { m.putAll(it) }; l.asReversed().forEach { m.putAll(it) }; if (leveled) nx.clear(); l.clear(); nx.add(0, m); disk += m.size; compact(i + 1) }
    /** Where [k] was found and how many tables were opened, newest first. */
    fun get(k: Int): Pair<Int?, Int> { memtable[k]?.let { return it to 0 }; var n = 0; for (l in levels) for (t in l) { n++; t[k]?.let { return it to n } }; return null to n }
    val writeAmp get() = if (user == 0) 0.0 else disk.toDouble() / user
    val stored get() = levels.sumOf { l -> l.sumOf { it.size } }; val live get() = levels.flatten().flatMap { it.keys }.toSet().size
}

class Bloom(val m: Int, val k: Int) { val bits = BooleanArray(m); val items = LinkedHashSet<String>()
    fun at(s: String): List<Int> { val h = hash64(s); val a = (h ushr 32).toInt(); val b = h.toInt() or 1; return (0 until k).map { Math.floorMod(a + it * b, m) } }
    fun add(s: String) { items += s; at(s).forEach { bits[it] = true } }
    fun has(s: String) = at(s).all { bits[it] }
    companion object { fun fp(m: Int, k: Int, n: Int) = (1 - exp(-k.toDouble() * n / m)).pow(k) } }

fun hash64(s: String): Long { var h = -0x340d631b7bdddcdbL; for (b in s.toByteArray()) { h = h xor (b.toLong() and 0xff); h *= 0x100000001b3L }; h = h xor (h ushr 33); h *= -0xae502812aa7333L; h = h xor (h ushr 33); h *= -0x3b314601e57a13adL; return h xor (h ushr 33) }

// ---- caches
fun zipf(n: Int, s: Double, r: Random, count: Int): IntArray { val w = DoubleArray(n) { 1.0 / (it + 1).toDouble().pow(s) }; val c = DoubleArray(n); var t = 0.0; for (i in 0 until n) { t += w[i]; c[i] = t }; return IntArray(count) { val x = r.nextDouble() * t; val j = java.util.Arrays.binarySearch(c, x); if (j < 0) minOf(-j - 1, n - 1) else j } }
/** The share of [trace] that a cache of [size] answers under a policy: lru, lfu, fifo, random, or best (Belady's, which knows the future). */
fun hitRate(policy: String, size: Int, trace: IntArray): Double { if (size <= 0) return 0.0; var hit = 0
    when (policy) {
        "lru", "fifo" -> { val m = object : LinkedHashMap<Int, Boolean>(16, .75f, policy == "lru") { override fun removeEldestEntry(e: MutableMap.MutableEntry<Int, Boolean>) = size > 0 && this.size > size }; for (k in trace) if (m[k] != null) hit++ else m[k] = true }
        "lfu" -> { val f = HashMap<Int, Int>(); val at = HashMap<Int, Int>(); trace.forEachIndexed { i, k -> if (k in f) { hit++; f[k] = f[k]!! + 1 } else { if (f.size >= size) { val v = f.keys.minWith(compareBy({ f[it]!! }, { at[it]!! })); f.remove(v); at.remove(v) }; f[k] = 1 }; at[k] = i } }
        "random" -> { val r = Random(5); val l = ArrayList<Int>(); val s = HashSet<Int>(); for (k in trace) if (k in s) hit++ else { if (l.size >= size) { val i = r.nextInt(l.size); s.remove(l[i]); l[i] = k } else l += k; s += k } }
        "best" -> { val nx = IntArray(trace.size); val last = HashMap<Int, Int>(); for (i in trace.indices.reversed()) { nx[i] = last[trace[i]] ?: Int.MAX_VALUE; last[trace[i]] = i }; val c = HashMap<Int, Int>(); trace.forEachIndexed { i, k -> if (k in c) hit++ else if (c.size >= size) c.remove(c.maxBy { it.value }.key); c[k] = nx[i] } }
        else -> error(policy) }
    return hit.toDouble() / trace.size }
/** Misses when a [n]×[n] grid of 8-byte numbers is walked by rows or by columns, with 64-byte lines and room for [lines] of them. */
fun gridMisses(n: Int, lines: Int, byRow: Boolean): Pair<Int, List<Boolean>> { val c = object : LinkedHashMap<Int, Boolean>(16, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<Int, Boolean>) = size > lines }; val out = ArrayList<Boolean>(); for (i in 0 until n) for (j in 0 until n) { val a = if (byRow) i * n + j else j * n + i; val l = a / 8; out += c[l] == null; c[l] = true }; return out.count { it } to out }

// ---- networks and load
/** One congestion window per round trip, in segments. [bdp] is what the path holds, [buffer] what the router queues on top. */
fun cwnd(rounds: Int, bdp: Int, buffer: Int, algo: String, lossAt: Set<Int> = emptySet()): List<Double> { val out = ArrayList<Double>(); var w = 10.0; var ss = Double.MAX_VALUE; var wmax = 0.0; var since = 0
    for (i in 0 until rounds) { out += w; val lost = w > bdp + buffer || i in lossAt
        if (algo == "bbr") { w = if (w < bdp && ss == Double.MAX_VALUE) minOf(w * 2, bdp * 1.25) else { ss = 0.0; bdp * when (i % 8) { 0 -> 1.25; 1 -> .75; else -> 1.0 } }; continue }
        if (lost) { wmax = w; w = maxOf(w * (if (algo == "cubic") .7 else .5), 2.0); ss = w; since = 0 }
        else if (w < ss) w = minOf(w * 2, ss) else if (algo == "cubic") { since++; val k = cbrt(wmax * .3 / .4); val t = since * .2; w = maxOf(.4 * (t - k).pow(3) + wmax, w + .1) } else w += 1.0 }
    return out }

/** Mean time in the system for an M/M/c queue, as a multiple of the service time. */
fun mmc(rho: Double, c: Int): Double { if (rho >= 1) return Double.POSITIVE_INFINITY; val a = rho * c; var sum = 0.0; var t = 1.0; for (k in 0 until c) { sum += t; t *= a / (k + 1) }; val pw = t / (1 - rho) / (sum + t / (1 - rho)); return 1 + pw / (c * (1 - rho)) }
/** Simulated times in the system for the same queue. */
fun queueRun(rho: Double, c: Int, n: Int, r: Random, cv: Double = 1.0): DoubleArray { val free = java.util.PriorityQueue<Double>(); repeat(c) { free += 0.0 }; var t = 0.0; fun svc() = if (cv <= 0) 1.0 else if (cv <= 1.0) (1 - cv) + cv * -ln(1 - r.nextDouble()) else { val p = .5 * (1 + sqrt((cv * cv - 1) / (cv * cv + 1))); val x = -ln(1 - r.nextDouble()); if (r.nextDouble() < p) x / (2 * p) else x / (2 * (1 - p)) }
    return DoubleArray(n) { t += -ln(1 - r.nextDouble()) / (rho * c); val s = maxOf(t, free.poll()!!); val e = s + svc(); free += e; e - t } }
fun DoubleArray.pct(p: Double): Double { if (isEmpty()) return 0.0; val s = sortedArray(); return s[(ceil(p * size).toInt() - 1).coerceIn(0, size - 1)] }

/** Load on a service during and after an outage. Policies: none, now, fixed, backoff, jitter, budget. */
fun retryStorm(policy: String, cap: Int = 120, base: Int = 80, ticks: Int = 90, down: IntRange = 10..22, tries: Int = 5, seed: Long = 3): List<Triple<Int, Int, Int>> { val r = Random(seed); val at = Array(ticks + 200) { ArrayList<Int>() }; val out = ArrayList<Triple<Int, Int, Int>>(); var tokens = 10.0
    for (t in 0 until ticks) { val now = ArrayList<Int>(); repeat(base) { now += 0 }; now += at[t]; tokens = minOf(10.0, tokens + base * .1); val can = if (t in down) 0 else if (now.size > cap * 2) (cap * .55).toInt() else cap; now.shuffle(r); val ok = minOf(can, now.size); out += Triple(now.size, ok, cap)
        for (k in now.drop(ok)) { if (policy == "none" || k >= tries) continue; if (policy == "budget") { if (tokens < 1) continue; tokens-- }
            val d = when (policy) { "now" -> 1; "fixed" -> 3; "backoff" -> 1 shl minOf(k + 1, 5); else -> 1 + r.nextInt(1 shl minOf(k + 2, 6)) }; at[t + d] += k + 1 } }
    return out }

/** Database queries per tick when one hot key expires every [ttl]. Policies: none, lock, early. */
fun stampede(policy: String, rps: Int = 40, ttl: Int = 20, load: Int = 4, ticks: Int = 90): IntArray { val db = IntArray(ticks); var fresh = 0; var busy = -1; val r = Random(2); var expire = ttl; val inflight = ArrayList<Int>()
    for (t in 0 until ticks) { inflight.removeAll { if (it <= t) { expire = t + ttl; true } else false }; repeat(rps) { val gone = t >= expire
            when (policy) { "none" -> if (gone) { db[t]++; inflight += t + load }; "lock" -> if (gone && inflight.isEmpty()) { db[t]++; inflight += t + load }
                else -> { val p = exp((t - expire).toDouble() / 1.6) * .12; if ((gone || r.nextDouble() < p) && inflight.isEmpty()) { db[t]++; inflight += t + load } } } } }; return db }

fun tailOdds(p: Double, n: Int) = 1 - (1 - p).pow(n)

// ---- placement
class Ring(val vnodes: Int) { val at = java.util.TreeMap<Long, String>(); val names = LinkedHashSet<String>()
    fun add(s: String) { names += s; for (i in 0 until vnodes) at[hash64("$s#$i")] = s }
    fun remove(s: String) { names -= s; at.values.removeAll { it == s } }
    fun of(key: String): String? { if (at.isEmpty()) return null; return (at.ceilingEntry(hash64(key)) ?: at.firstEntry())!!.value }
    fun load(keys: Int) = names.associateWith { 0 }.toMutableMap().also { m -> for (i in 0 until keys) of("key$i")?.let { m[it] = m[it]!! + 1 } } }

/** Rounds until everyone knows: each round every informed node tells [fan] others at random. */
fun gossip(n: Int, fan: Int, loss: Double, r: Random, max: Int = 40): List<BooleanArray> { val out = ArrayList<BooleanArray>(); var k = BooleanArray(n); k[0] = true; out += k; while (k.any { !it } && out.size < max) { val nx = k.copyOf(); for (i in 0 until n) if (k[i]) repeat(fan) { val j = r.nextInt(n); if (r.nextDouble() >= loss) nx[j] = true }; k = nx; out += k }; return out }

// ---- agreement
/** Raft on a tick clock: elections, log replication and commit, with nodes that can be stopped and a network that can be cut. */
class Raft(val n: Int = 5, seed: Long = 7) {
    data class Entry(val term: Int, val v: Int)
    class Node(val id: Int) { var term = 0; var vote = -1; var role = "follower"; val log = ArrayList<Entry>(); var commit = 0; var timer = 0; var up = true; val votes = HashSet<Int>(); var side = 0; lateinit var next: IntArray; lateinit var match: IntArray }
    data class Wire(val from: Int, val to: Int, val at: Int, val kind: String, val term: Int, val a: Int = 0, val b: Int = 0, val entries: List<Entry> = emptyList(), val commit: Int = 0, val sent: Int = 0)
    private val r = Random(seed); val nodes = List(n) { Node(it) }; val wires = ArrayList<Wire>(); var t = 0; private set; val story = ArrayList<String>(); private var nextV = 1
    init { nodes.forEach { arm(it) } }
    private fun arm(x: Node) { x.timer = 18 + r.nextInt(18) }
    fun leader() = nodes.filter { it.up && it.role == "leader" }.maxByOrNull { it.term }
    private fun send(w: Wire) { wires += w.copy(sent = t, at = t + 3 + r.nextInt(2)) }
    private fun say(s: String) { story += s; if (story.size > 60) story.removeAt(0) }
    private fun lastTerm(x: Node) = x.log.lastOrNull()?.term ?: 0
    private fun down(x: Node, term: Int) { if (term > x.term) { x.term = term; x.vote = -1 }; if (x.role != "follower") { say("${x.name} steps down: it saw term $term."); x.role = "follower" } }
    private val Node.name get() = "S${id + 1}"
    fun tick() { t++; val due = wires.filter { it.at <= t }; wires.removeAll(due.toSet()); for (w in due) { val x = nodes[w.to]; if (x.up && x.side == nodes[w.from].side) get(x, w) }
        for (x in nodes) { if (!x.up) continue; x.timer--; if (x.timer > 0) continue
            if (x.role == "leader") { x.timer = 6; beat(x) } else { x.term++; x.role = "candidate"; x.vote = x.id; x.votes.clear(); x.votes += x.id; arm(x); say("${x.name} heard nothing, so it stands in term ${x.term}."); for (y in nodes) if (y !== x) send(Wire(x.id, y.id, 0, "vote?", x.term, x.log.size, lastTerm(x))) } } }
    private fun beat(x: Node) { for (y in nodes) if (y !== x) { val p = x.next[y.id]; send(Wire(x.id, y.id, 0, "append", x.term, p, if (p > 0) x.log[p - 1].term else 0, x.log.drop(p).toList(), x.commit)) } }
    private fun get(x: Node, w: Wire) { if (w.term > x.term) { if (x.role == "follower") { x.term = w.term; x.vote = -1 } else down(x, w.term) }
        when (w.kind) {
            "vote?" -> { val fresh = w.b > lastTerm(x) || w.b == lastTerm(x) && w.a >= x.log.size; val ok = w.term == x.term && (x.vote == -1 || x.vote == w.from) && fresh; if (ok) { x.vote = w.from; arm(x) } else if (w.term == x.term && !fresh) say("${x.name} refuses S${w.from + 1}: its log is behind."); send(Wire(x.id, w.from, 0, if (ok) "yes" else "no", x.term)) }
            "yes" -> if (x.role == "candidate" && w.term == x.term) { x.votes += w.from; if (x.votes.size * 2 > n) { x.role = "leader"; x.next = IntArray(n) { x.log.size }; x.match = IntArray(n); x.timer = 0; say("${x.name} has ${x.votes.size} of $n votes and leads term ${x.term}.") } }
            "append" -> { if (w.term < x.term) { send(Wire(x.id, w.from, 0, "nack", x.term)); return }; if (x.role != "follower") x.role = "follower"; arm(x)
                if (w.a > x.log.size || w.a > 0 && x.log[w.a - 1].term != w.b) { send(Wire(x.id, w.from, 0, "behind", x.term, minOf(w.a - 1, x.log.size).coerceAtLeast(0))); return }
                w.entries.forEachIndexed { i, e -> val at = w.a + i; if (at < x.log.size && x.log[at].term != e.term) { say("${x.name} drops ${x.log.size - at} entr${if (x.log.size - at == 1) "y" else "ies"} that never reached a majority."); while (x.log.size > at) x.log.removeAt(x.log.size - 1) }; if (at >= x.log.size) x.log += e }
                x.commit = maxOf(x.commit, minOf(w.commit, w.a + w.entries.size)); send(Wire(x.id, w.from, 0, "ok", x.term, w.a + w.entries.size)) }
            "ok" -> if (x.role == "leader" && w.term == x.term) { x.match[w.from] = maxOf(x.match[w.from], w.a); x.next[w.from] = maxOf(x.next[w.from], w.a); for (k in x.log.size downTo x.commit + 1) if (x.log[k - 1].term == x.term && 1 + (0 until n).count { it != x.id && x.match[it] >= k } > n / 2) { x.commit = k; say("Entry $k is on a majority. ${x.name} commits it."); break } }
            "behind" -> if (x.role == "leader" && w.term == x.term) x.next[w.from] = w.a } }
    /** A client's write. Returns false when the node asked is not leading. */
    fun write(to: Node? = leader()): Boolean { val x = to ?: return false; if (!x.up || x.role != "leader") return false; x.log += Entry(x.term, nextV++); x.timer = 0; return true }
    fun toggle(i: Int) { val x = nodes[i]; x.up = !x.up; if (x.up) { x.role = "follower"; arm(x); say("${x.name} restarts with the log it had on disk.") } else say("${x.name} stops.") }
    /** Puts [minority] on its own side of a broken network; an empty set heals it. */
    fun cut(minority: Set<Int>) { nodes.forEach { it.side = if (it.id in minority) 1 else 0 }; say(if (minority.isEmpty()) "The network heals." else "The network splits: ${minority.joinToString(" and ") { "S${it + 1}" }} on one side.") }
    /** Raft's safety property: two nodes never commit different entries at the same place. */
    fun safe(): Boolean = (0 until nodes.maxOf { it.commit }).all { k -> nodes.filter { it.commit > k }.map { it.log[k] }.distinct().size == 1 }
}

// ---- serving language models
data class Slot(val req: Int, val from: Int, val until: Int, val lane: Int, val useful: Int)
/** Static batching waits for the longest answer in a batch; continuous batching refills a lane as soon as it is free. */
fun batching(lengths: List<Int>, lanes: Int, continuous: Boolean): List<Slot> { val out = ArrayList<Slot>(); if (continuous) { val free = IntArray(lanes); lengths.forEachIndexed { i, n -> val l = free.indices.minBy { free[it] }; out += Slot(i, free[l], free[l] + n, l, n); free[l] += n } } else { var t = 0; lengths.withIndex().chunked(lanes).forEach { b -> val m = b.maxOf { it.value }; b.forEachIndexed { l, (i, n) -> out += Slot(i, t, t + m, l, n) }; t += m } }; return out }
