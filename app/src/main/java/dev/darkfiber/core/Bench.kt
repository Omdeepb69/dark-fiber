package dev.darkfiber.core

import java.util.PriorityQueue
import java.util.Random

/** What the outside world sends, and what one request costs. The cost numbers are the assumptions the app shows next to every result. */
data class Load(val rps: Double = 50.0, val reads: Double = .8, val clients: Int = 100, val hit: Double = .9, val cpuMs: Double = 4.0, val queryMs: Double = 5.0, val writeMs: Double = 8.0, val dbCores: Int = 4,
    val jobMs: Double = 20.0, val extShare: Double = 1.0, val clientRetries: Int = 0, val giveUpMs: Double = 10_000.0) {
    companion object { fun parse(s: String): Load { val m = Regex("""(\w+)=([\d.]+)""").findAll(s).associate { it.groupValues[1] to it.groupValues[2].toDouble() }; val d = Load()
        return Load(m["rps"] ?: d.rps, m["reads"] ?: d.reads, m["clients"]?.toInt() ?: d.clients, m["hit"] ?: d.hit, m["cpu"] ?: d.cpuMs, m["query"] ?: d.queryMs, m["write"] ?: d.writeMs, m["cores"]?.toInt() ?: d.dbCores, m["job"] ?: d.jobMs, m["ext"] ?: d.extShare, m["retries"]?.toInt() ?: d.clientRetries, m["giveup"] ?: d.giveUpMs) } }
}
/** The same five faults as Covise. [to] is set for faults on a connection. */
data class Fault(val kind: String, val node: String, val to: String? = null, val amount: Double = 0.0, val from: Double = 0.0, val until: Double = Double.MAX_VALUE) {
    val text get() = when (kind) { "crash" -> "$node: one replica crashed"; "stop" -> "$node stopped"; "pause" -> "$node frozen"; "latency" -> "$node → $to +${amount.toInt()} ms"; else -> "$node → $to losing ${amount.toInt()}%" }
    companion object { fun parse(s: String): Fault { val p = s.trim().split(Regex("\\s+")); return if (p[0] in setOf("crash", "stop", "pause")) Fault(p[0], p[1]) else Fault(p[0], p[1], p[2], p[3].toDouble()) } }
}

class Hist { private val v = DoubleArray(4096); var n = 0; private set; private var seen = 0; private val r = Random(1); fun add(x: Double) { seen++; if (n < v.size) v[n++] = x else { val k = r.nextInt(seen); if (k < v.size) v[k] = x } }
    val count get() = seen; fun p(q: Double): Double { if (n == 0) return 0.0; val s = v.copyOf(n); s.sort(); return s[((n - 1) * q).toInt()] }; fun clear() { n = 0; seen = 0 } }

data class NodeStat(val up: Int, val of: Int, val util: Double, val queue: Int, val rate: Double, val what: String)
data class EdgeStat(val rate: Double, val p95: Double, val errors: Double, val open: Boolean)
data class Frame(val t: Double, val rate: Double, val ok: Double, val errors: Double, val p50: Double, val p95: Double, val p99: Double, val nodes: Map<String, NodeStat>, val edges: List<EdgeStat>, val causes: Map<String, Int>)

/**
 * A discrete-event simulation of a design, block by block, using the behaviour Covise documents: a connection is held for the
 * whole request once a query needs it, a Python process has one core, connect failures are retried but slow answers are not,
 * and each process keeps its own circuit breaker.
 */
class Bench(val m: Model, var load: Load, seed: Long = 7) {
    private val d = m.d; private val rnd = Random(seed); private var seq = 0L
    private class Ev(val t: Double, val n: Long, val f: () -> Unit)
    private val q = PriorityQueue<Ev>(1024) { a, b -> if (a.t != b.t) a.t.compareTo(b.t) else a.n.compareTo(b.n) }
    var now = 0.0; private set
    val faults = ArrayList<Fault>()
    private fun after(ms: Double, f: () -> Unit) { q.add(Ev(now + ms / 1000, seq++, f)) }
    private fun exp(mean: Double) = if (mean <= 0) 0.0 else mean * (.6 - .4 * Math.log(1 - rnd.nextDouble()))

    /** Something that serves [size] at once and makes the rest wait in line. */
    private inner class Pool(val size: Int) { var used = 0; val wait = java.util.ArrayDeque<() -> Unit>(); private var area = 0.0; private var last = now
        private fun tick() { area += used * (now - last); last = now }
        fun take(f: () -> Unit) { if (used < size) { tick(); used++; f() } else wait.addLast(f) }
        fun free() { val f = wait.pollFirst(); if (f != null) f() else { tick(); used-- } }
        fun use(ms: Double, f: () -> Unit) = take { after(ms) { free(); f() } }
        fun utilAndReset(dt: Double): Double { tick(); val u = if (dt > 0) area / dt / size else 0.0; area = 0.0; return u } }

    private class Breaker { var fails = 0; var openUntil = -1.0; var trial = false }
    private inner class Rep(val node: Node, val i: Int) { val cpu = Pool(node.cores); val pools = HashMap<BEdge, Pool>(); val br = HashMap<BEdge, Breaker>(); var active = 0; var epoch = 0
        fun pool(e: BEdge) = pools.getOrPut(e) { Pool(when (m.proto(e)) { "sql" -> 2 * m.i(e, "poolSize", 5) * node.procs; "mongo" -> m.i(e, "poolSize", 20) * node.procs; else -> 50 * node.procs }) } }
    private inner class Chan(val broker: String, val name: String) { val ready = java.util.ArrayDeque<Int>(); var inFlight = 0; var dead = 0; var delayed = 0; val depth get() = ready.size + inFlight + delayed; var consumers = ArrayList<() -> Unit>() }
    private inner class Node(val n: BNode) { val procs = if (n.type == "fastapi-service") m.i(n, "processes") else 1
        val cores = when (m.cat[n.type]?.category) { "database" -> if (n.type == "pgbouncer") m.i(n, "poolSize", 20) else load.dbCores; "compute", "frontend" -> procs; "cache" -> 1; else -> 64 }
        val reps = List(m.replicas(n)) { Rep(this, it) }; val out = d.edges.withIndex().filter { it.value.from == n.id && m.proto(it.value) != null }; var arrivals = 0; var tokens = m.i(n, "rateLimitBurst", 0).toDouble(); var tokAt = 0.0
        fun hit(kind: String) = faults.firstOrNull { it.kind == kind && it.node == n.id && now >= it.from && now < it.until }
        val stopped get() = hit("stop") != null; val paused get() = hit("pause"); fun down(r: Int) = stopped || r == 0 && hit("crash") != null
        fun ups() = reps.filter { !down(it.i) } }
    private val nodes = LinkedHashMap<String, Node>().also { for (n in d.nodes) it[n.id] = Node(n) }
    private val chans = LinkedHashMap<String, Chan>()
    private fun chan(e: BEdge) = chans.getOrPut(e.to + "/" + m.channel(e)) { Chan(e.to, m.channel(e)) }
    private val entry = nodes.values.filter { m.cat[it.n.type]?.entry == true }.ifEmpty { nodes.values.filter { n -> m.cat[n.n.type]?.serves?.contains("http") == true && d.edges.none { it.to == n.n.id } && m.cat[n.n.type]?.category != "external" } }

    // ---- statistics for the current window and the whole run
    private class ES { var n = 0; var err = 0; val h = Hist() }
    private val es = List(d.edges.size) { ES() }; private val lat = Hist(); private var done = 0; private var fails = 0; private var sent = 0; private val causes = LinkedHashMap<String, Int>()
    val allCauses = LinkedHashMap<String, Int>(); var total = Hist(); var totalDone = 0; var totalFail = 0; var lost = 0; var late = 0
    private var frameAt = 0.0
    private fun fail(c: String) { causes.merge(c, 1, Int::plus); allCauses.merge(c, 1, Int::plus) }
    fun resetTotals() { total = Hist(); totalDone = 0; totalFail = 0; allCauses.clear() }

    init { for (e in d.edges) if (m.consumes(e)) consume(e); if (entry.isNotEmpty()) after(0.0, ::arrive) }

    private fun arrive() { val r = load.rps; if (r > 0) { sent++; request(rnd.nextDouble() < load.reads, load.clientRetries) }; after(if (r > 0) -1000 / r * Math.log(1 - rnd.nextDouble()) else 100.0, ::arrive) }
    private fun request(read: Boolean, retries: Int) { val t0 = now; val e = entry[rnd.nextInt(entry.size)]; var over = false
        fun end(err: String?) { if (over) { late++; return }; over = true; val ms = (now - t0) * 1000; done++; totalDone++; if (err != null) { fails++; totalFail++; fail(err) } else { lat.add(ms); total.add(ms) }; if (err != null && retries > 0) { sent++; request(read, retries - 1) } }
        after(load.giveUpMs) { if (!over) { end("the client gave up after ${(load.giveUpMs / 1000).toInt()} s"); late-- } }
        serve(e, read, null) { end(it) } }

    /** Runs a request at [n]; [k] gets null for success or the reason it failed. */
    private fun serve(n: Node, read: Boolean, via: Int?, k: (String?) -> Unit) { n.arrivals++
        if (n.stopped) return k("${n.n.id} refused the connection"); val p = n.paused; if (p != null) { after((p.until.coerceAtMost(now + 3600) - now) * 1000 + 1) { serve(n, read, via, k) }; return }
        if (n.n.type == "nginx") gateway(n, read, k) else k("unexpected") }

    private fun gateway(n: Node, read: Boolean, k: (String?) -> Unit) {
        if (m.b(n.n, "rateLimitEnabled")) { // one bucket stands for one client; many clients share the load evenly
            val rate = m.i(n.n, "rateLimitRps", 100).toDouble() * load.clients; val burst = m.i(n.n, "rateLimitBurst", 200).toDouble() * load.clients
            n.tokens = minOf(burst, n.tokens + (now - n.tokAt) * rate); n.tokAt = now; if (n.tokens < 1) return k("429: rate limit at ${n.n.id}"); n.tokens -= 1 }
        val outs = n.out.filter { m.proto(it.value) == "http" }; if (outs.isEmpty()) return after(1.0) { k(null) }
        if (read && m.b(n.n, "cacheEnabled") && rnd.nextDouble() < load.hit) return after(.6) { k(null) }
        val (i, e) = outs[rnd.nextInt(outs.size)].let { it.index to it.value }; http(n, null, i, e, read, 60_000.0, k) }

    private fun fault(kind: String, e: BEdge) = faults.firstOrNull { it.kind == kind && it.node == e.from && it.to == e.to && now >= it.from && now < it.until }
    /** The network's part of one call. Loss costs a retransmission each time, and at 100% nothing ever arrives. */
    private fun wire(e: BEdge, f: () -> Unit) { var ms = .3 + (fault("latency", e)?.let { it.amount } ?: 0.0); val l = fault("loss", e)?.amount ?: 0.0; if (l >= 100) return; var rto = 200.0; while (rnd.nextDouble() * 100 < l) { ms += rto; rto *= 2 }; after(ms, f) }

    private fun pick(t: Node, how: String): Rep? { val u = t.ups(); if (u.isEmpty()) return null; return when (how) { "least_conn" -> u.minByOrNull { it.active * 1000 + rnd.nextInt(1000) }; else -> u[rnd.nextInt(u.size)] } }

    /** One HTTP call with the connection's own policy: breaker, timeout, and retries on connection failure only. */
    private fun http(from: Node, rep: Rep?, i: Int, e: BEdge, read: Boolean, timeout: Double, k: (String?) -> Unit) { val t = nodes[e.to]!!; val s = es[i]; val t0 = now; var over = false
        val br = if (rep != null && m.s(e, "circuitBreaker") == "true") rep.br.getOrPut(e) { Breaker() } else null
        if (br != null && br.openUntil > now || br?.trial == true) { s.n++; s.err++; return after(.2) { k("circuit open: ${e.from} → ${e.to}") } }
        if (br != null && br.openUntil > 0) br.trial = true
        fun end(err: String?) { if (over) return; over = true; s.n++; if (err != null) s.err++; s.h.add((now - t0) * 1000); if (br != null) { val wasTrial = br.trial; br.trial = false; if (err == null) { br.fails = 0; br.openUntil = -1.0 } else if (++br.fails >= m.i(e, "failureThreshold", 5) || wasTrial) { br.openUntil = now + m.i(e, "openSeconds", 10); br.fails = 0 } }; k(err) }
        after(timeout) { end("timeout after ${if (timeout < 1000) "${timeout.toInt()} ms" else "${"%.1f".format(java.util.Locale.ROOT, timeout / 1000).removeSuffix(".0")} s"}: ${e.from} → ${e.to}") }
        fun attempt(left: Int) { wire(e) { if (over) return@wire
            if (t.n.type == "external-api") return@wire external(t) { end(it) }
            val p = t.paused; if (p != null) { t.arrivals++; after((p.until.coerceAtMost(now + 3600) - now) * 1000 + 1) { if (!over) attempt(0) }; return@wire }
            val r = pick(t, if (from.n.type == "nginx") m.s(from.n, "loadBalancing") else "random")
            if (r == null) { if (left > 0) after(50.0 * (3 - left).coerceAtLeast(1)) { if (!over) attempt(left - 1) } else end("${e.to} is down") } else work(t, r, read, i) { end(it) } } }
        attempt(m.i(e, "retries", 2)) }

    private fun external(t: Node, k: (String?) -> Unit) { t.arrivals++; if (t.stopped) return k("${t.n.id} is down"); val p = t.paused; if (p != null) { after((p.until.coerceAtMost(now + 3600) - now) * 1000 + 1) { k(null) }; return }
        val lim = m.i(t.n, "mockRateLimitRps", 0); if (lim > 0) { t.tokens = minOf(lim.toDouble(), t.tokens + (now - t.tokAt) * lim); t.tokAt = now; if (t.tokens < 1) return after(5.0) { k("429 from ${t.n.id}") }; t.tokens -= 1 }
        after(exp(m.i(t.n, "mockLatencyMs", 300).toDouble())) { k(if (rnd.nextDouble() * 100 < m.i(t.n, "mockFailurePercent", 0)) "${t.n.id} answered 5xx" else null) } }

    /** A request inside a service: CPU, then its calls in order (cache, database, services, broker), then CPU again. */
    private fun work(n: Node, r: Rep, read: Boolean, via: Int, k: (String?) -> Unit) { n.arrivals++; r.active++; val held = ArrayList<Pool>(); var over = false
        fun end(err: String?) { if (over) return; over = true; held.forEach { it.free() }; r.active--; k(err) }
        // A crash takes the requests on that replica with it.
        val crash = faults.any { it.kind == "crash" && it.node == n.n.id }; if (crash && r.i == 0) { fun watch() { if (over) return; if (n.down(0)) end("${n.n.id}: the replica crashed mid-request") else after(100.0) { watch() } }; after(100.0) { watch() } }
        r.cpu.use(exp(load.cpuMs * .6)) { var hit = false; val outs = n.out.sortedBy { order(it.value) }; val reps = n.out.filter { d.type(it.value.to) == "postgres-replica" }; val from = if (reps.size > 1) reps[rnd.nextInt(reps.size)].index else reps.firstOrNull()?.index // a read goes to one of the replicas
            fun next(j: Int) { if (over) return; if (j == outs.size) { r.cpu.use(exp(load.cpuMs * .4)) { end(null) }; return }
                val (i, e) = outs[j].let { it.index to it.value }; val ty = d.type(e.to); fun go(err: String?) { if (err != null) end(err) else next(j + 1) }
                when (m.proto(e)) {
                    "redis" -> if (!read) next(j + 1) else store(i, e, .3) { x -> hit = x == null && rnd.nextDouble() < load.hit; if (x != null) end(x) else next(j + 1) }
                    "sql" -> { val isRep = ty == "postgres-replica"; if (read && hit || isRep && (!read || i != from) || !isRep && read && from != null) next(j + 1) else { val p = r.pool(e); p.take { if (over) p.free() else { held += p; store(i, e, if (read) load.queryMs else load.writeMs) { go(it) } } } } }
                    "mongo", "search", "cql", "vector" -> if (read && hit) next(j + 1) else store(i, e, if (read) load.queryMs else load.writeMs) { go(it) }
                    "s3" -> if (read) next(j + 1) else store(i, e, 25.0) { go(it) }
                    "http" -> if (ty == "external-api" && rnd.nextDouble() >= load.extShare) next(j + 1) else http(n, r, i, e, read, m.i(e, "timeoutMs", 5000).toDouble()) { go(it) }
                    "amqp", "kafka", "nats" -> if (m.consumes(e) || read && load.reads < 1.0) next(j + 1) else publish(i, e) { go(it) }
                    else -> next(j + 1) } }
            next(0) } }
    private fun order(e: BEdge) = when (m.proto(e)) { "redis" -> 0; "sql" -> 1; "mongo", "search", "cql", "vector" -> 2; "http" -> 3; "s3" -> 4; else -> 5 }

    private fun store(i: Int, e: BEdge, ms: Double, k: (String?) -> Unit) { val t = nodes[e.to]!!; val s = es[i]; val t0 = now; fun end(err: String?) { s.n++; if (err != null) s.err++; s.h.add((now - t0) * 1000); k(err) }
        wire(e) { t.arrivals++; if (t.stopped || t.down(0)) return@wire end("${e.to} is down"); val p = t.paused; if (p != null) { after((p.until.coerceAtMost(now + 3600) - now) * 1000 + 1) { store(i, e, ms, k) }; return@wire }
            if (t.n.type == "pgbouncer") { val nx = t.out.firstOrNull() ?: return@wire end("${e.to} has no database"); val pool = t.reps[0].cpu; pool.take { store(nx.index, nx.value, ms) { pool.free(); end(it) } } }
            else t.reps[0].cpu.use(exp(ms)) { end(null) } } }

    private fun publish(i: Int, e: BEdge, k: (String?) -> Unit) { val t = nodes[e.to]!!; val s = es[i]; val c = chan(e); val outbox = m.s(e, "delivery") == "outbox"
        fun put() { t.arrivals++; c.ready.addLast(0); c.consumers.forEach { it() } }
        if (outbox) { fun relay() { if (t.stopped || t.down(0) || t.paused != null) after(500.0) { relay() } else put() }; after(20.0) { s.n++; s.h.add(1.0); relay() }; return k(null) }
        wire(e) { s.n++; if (t.stopped || t.down(0) || t.paused != null) { s.err++; lost++; k("${e.to} is down, message lost") } else after(.8) { s.h.add(1.2); put(); k(null) } } }

    /** A worker's side of a queue. Prefetch (or partitions) is how many messages are in hand; its one process does the CPU part. */
    private fun consume(e: BEdge) { val w = nodes[e.from]!!; val c = chan(e); val i = d.edges.indexOf(e); val kafka = d.type(e.to) == "kafka"; val slots = if (kafka) minOf(m.i(e, "partitions", 3), Int.MAX_VALUE) else m.i(e, "prefetch", 10) * w.reps.size; var busy = 0; val max = m.i(e, "maxRetries", 3); val outs = w.out.filter { !m.consumes(it.value) }.sortedBy { order(it.value) }
        fun pump() { while (busy < slots && c.ready.isNotEmpty() && w.ups().isNotEmpty() && w.paused == null && !nodes[e.to]!!.stopped) { val tries = c.ready.pollFirst()!!; val ups = w.ups(); val r = ups[busy % ups.size]; busy++; c.inFlight++; w.arrivals++; val t0 = now
            fun fin(err: String?) { busy--; c.inFlight--; es[i].n++; es[i].h.add((now - t0) * 1000); if (err != null) { es[i].err++; if (tries >= max) { c.dead++; fail("dead-lettered: ${c.name}") } else { c.delayed++; after(500.0 * (1 shl tries)) { c.delayed--; c.ready.addLast(tries + 1); pump() } } }; pump() }
            r.cpu.use(exp(load.jobMs)) { fun next(j: Int) { if (j == outs.size) return fin(null); val (k, x) = outs[j].let { it.index to it.value }; fun go(er: String?) { if (er != null) fin(er) else next(j + 1) }
                when (m.proto(x)) { "sql" -> { val p = r.pool(x); p.take { store(k, x, load.writeMs) { p.free(); go(it) } } }; "http" -> http(w, r, k, x, false, m.i(x, "timeoutMs", 5000).toDouble()) { go(it) }; "amqp", "kafka", "nats" -> publish(k, x) { go(it) }; "redis" -> store(k, x, .3) { go(it) }; else -> store(k, x, load.writeMs) { go(it) } } }; next(0) } } }
        c.consumers.add(::pump); fun beat() { pump(); after(250.0) { beat() } }; beat() }

    /** Moves time forward to [t] seconds, and stops early if the work grows out of hand. */
    fun run(t: Double, budget: Int = Int.MAX_VALUE): Boolean { var k = 0; while (true) { val e = q.peek() ?: break; if (e.t > t) break; if (++k > budget) return false; q.poll(); now = e.t; e.f() }; now = maxOf(now, t); return true }

    fun frame(): Frame { val dt = (now - frameAt).coerceAtLeast(1e-6); frameAt = now
        val ns = nodes.values.associate { n -> val u = n.reps.map { it.cpu.utilAndReset(dt) }; val pools = n.reps.flatMap { r -> r.pools.values.map { it.utilAndReset(dt) } }; val cu = u.maxOrNull() ?: 0.0; val pu = pools.maxOrNull() ?: 0.0
            val bc = chans.values.filter { it.broker == n.n.id }; val queue = if (n.n.type in BROKERS) bc.sumOf { it.depth } else n.reps.sumOf { r -> r.cpu.wait.size + r.pools.values.sumOf { it.wait.size } }
            val what = if (n.n.type in BROKERS) "waiting" else if (pu > cu && pu > .5) "pool" else "cpu"
            val s = NodeStat(if (n.stopped) 0 else n.ups().size, n.reps.size, if (n.n.type in BROKERS || m.cat[n.n.type]?.category in setOf("edge", "external")) 0.0 else maxOf(cu, pu).coerceAtMost(1.0), queue, n.arrivals / dt, what); n.arrivals = 0; n.n.id to s }
        val ed = es.mapIndexed { i, s -> EdgeStat(s.n / dt, s.h.p(.95), if (s.n == 0) 0.0 else s.err.toDouble() / s.n, nodes[d.edges[i].from]!!.reps.any { (it.br[d.edges[i]]?.openUntil ?: -1.0) > now }).also { s.n = 0; s.err = 0; s.h.clear() } }
        val f = Frame(now, sent / dt, (done - fails) / dt, if (done == 0) 0.0 else fails.toDouble() / done, lat.p(.5), lat.p(.95), lat.p(.99), ns, ed, LinkedHashMap(causes)); sent = 0; done = 0; fails = 0; lat.clear(); causes.clear(); return f }
    fun dead() = chans.values.sumOf { it.dead }
    fun backlog() = chans.values.sumOf { it.depth }
}

/** Limits as formulas, the way Covise's "Predict the Capacity" explains them. */
data class Limit(val block: String, val rps: Double, val formula: String)
object Capacity { fun of(m: Model, l: Load): List<Limit> { val o = ArrayList<Limit>(); val d = m.d; val gw = d.nodes.firstOrNull { it.type == "nginx" }
    if (gw != null && m.b(gw, "rateLimitEnabled")) o += Limit(gw.id, m.i(gw, "rateLimitRps", 100).toDouble() * l.clients, "${m.i(gw, "rateLimitRps", 100)} per client × ${l.clients} client${if (l.clients == 1) "" else "s"}")
    for (n in d.nodes.filter { it.type in SERVICES }) { val procs = m.replicas(n) * (if (n.type == "fastapi-service") m.i(n, "processes") else 1); val share = 1.0 / d.edges.count { it.from == gw?.id && m.proto(it) == "http" }.coerceAtLeast(1)
        if (d.edges.none { it.to == n.id }) continue; o += Limit(n.id, procs * 1000 / l.cpuMs / share, "$procs process${if (procs == 1) "" else "es"} ÷ ${l.cpuMs} ms of CPU per request")
        val out = d.edges.filter { it.from == n.id }; val cached = out.any { d.type(it.to) == "redis" }; val miss = if (cached) 1 - l.hit else 1.0; val ext = out.filter { d.type(it.to) == "external-api" }.sumOf { minOf(m.i(d.node(it.to)!!, "mockLatencyMs", 300), m.i(it, "timeoutMs", 5000)) } * l.extShare
        for (e in out.filter { m.proto(it) == "sql" }) { val rep = d.type(e.to) == "postgres-replica"; val nRep = out.count { d.type(it.to) == "postgres-replica" }; val rs = if (nRep > 0 && !rep) 0.0 else l.reads * miss / nRep.coerceAtLeast(1); val ws = if (rep) 0.0 else 1 - l.reads; val sh = (rs + ws) * share; if (sh <= 0) continue; val q = (rs * l.queryMs + ws * l.writeMs) / (rs + ws)
            val conns = 2 * m.i(e, "poolSize", 5) * procs; val hold = q + ext + l.cpuMs * .4; o += Limit("${n.id} → ${e.to}", conns * 1000 / hold / sh, "$conns connections ÷ ${"%.0f".format(java.util.Locale.ROOT, hold)} ms held${if (sh < .99) " ÷ ${"%.2f".format(java.util.Locale.ROOT, sh)} of requests need one" else ""}")
            if (d.type(e.to) != "pgbouncer") o += Limit(e.to, l.dbCores * 1000 / q / sh, "${l.dbCores} cores ÷ ${"%.1f".format(java.util.Locale.ROOT, q)} ms per query${if (sh < .99) " ÷ ${"%.2f".format(java.util.Locale.ROOT, sh)} of requests query it" else ""}") } }
    for (e in d.edges.filter { m.consumes(it) }) { val w = d.node(e.from)!!; val pub = d.edges.any { it.to == e.to && m.publishes(it) }; if (!pub) continue; val ws = if (l.reads < 1) 1 - l.reads else 1.0; val reps = m.replicas(w)
        val io = d.edges.filter { it.from == w.id && !m.consumes(it) }.sumOf { x -> if (d.type(x.to) == "external-api") m.i(d.node(x.to)!!, "mockLatencyMs", 300).toDouble() else l.writeMs }; val conc = if (d.type(e.to) == "kafka") m.i(e, "partitions", 3) else m.i(e, "prefetch", 10) * reps; val cpu = reps * 1000 / l.jobMs; val slots = conc * 1000 / (l.jobMs + io)
        o += Limit("${e.to} → ${w.id}", minOf(cpu, slots) / ws, if (cpu <= slots) "$reps worker${if (reps == 1) "" else "s"} ÷ ${l.jobMs.toInt()} ms CPU per message, ${"%.0f".format(java.util.Locale.ROOT, ws * 100)}% of requests publish" else "$conc in hand ÷ ${(l.jobMs + io).toInt()} ms per message") }
    return o.sortedBy { it.rps } } }

data class Goal(val metric: String, val max: Double) { val text get() = when (metric) { "err" -> "errors ≤ ${fmtPct(max)}"; "p95" -> "p95 ≤ ${max.toInt()} ms"; "p99" -> "p99 ≤ ${max.toInt()} ms"; "lost" -> if (max == 0.0) "no message lost" else "≤ ${max.toInt()} messages lost"; else -> "backlog ≤ ${max.toInt()}" } }
fun fmtPct(x: Double) = (x * 100).let { if (it >= 10 || it == Math.rint(it)) "${Math.round(it)}%" else "${"%.1f".format(java.util.Locale.ROOT, it)}%" }
data class Phase(val name: String, val seconds: Double, val faults: List<Fault>, val rps: Double?, val goals: List<Goal>)
data class Rule(val node: String, val key: String, val op: String, val value: String, val why: String)
data class GoalResult(val goal: Goal, val got: Double, val ok: Boolean)
data class PhaseResult(val phase: Phase, val goals: List<GoalResult>, val causes: Map<String, Int>)
data class Grade(val phases: List<PhaseResult>, val rules: List<Pair<Rule, Boolean>>, val frames: List<Frame>) { val passed get() = phases.all { p -> p.goals.all { it.ok } } && rules.all { it.second } }

data class Mission(val id: String, val title: String, val strand: Int, val level: Int, val concept: String, val brief: String, val goal: String, val load: Load, val phases: List<Phase>, val rules: List<Rule>, val hints: List<String>, val starter: String, val solution: String, val covise: String?, val debrief: String) {
    fun grade(d: Design, cat: Catalog, onFrame: (Frame) -> Unit = {}): Grade { val m = Model(d, cat); val b = Bench(m, load); var t = 3.0; b.run(t); b.frame(); val frames = ArrayList<Frame>()
        val ps = phases.map { p -> b.load = load.copy(rps = p.rps ?: load.rps); b.resetTotals(); val lost0 = b.lost + b.dead(); p.faults.forEach { b.faults += it.copy(from = t, until = t + p.seconds) }; val end = t + p.seconds
            while (t < end - 1e-9) { t = minOf(end, t + .5); b.run(t); val f = b.frame(); frames += f; onFrame(f) }
            PhaseResult(p, p.goals.map { g -> val v = when (g.metric) { "err" -> if (b.totalDone == 0) 1.0 else b.totalFail.toDouble() / b.totalDone; "p95" -> b.total.p(.95).let { if (b.total.count == 0) 1e9 else it }; "p99" -> b.total.p(.99).let { if (b.total.count == 0) 1e9 else it }; "lost" -> (b.lost + b.dead() - lost0).toDouble(); else -> b.backlog().toDouble() }; GoalResult(g, v, v <= g.max) }, LinkedHashMap(b.allCauses)) }
        return Grade(ps, rules.map { it to holds(it, m) }, frames) }
    private fun holds(r: Rule, m: Model): Boolean { if (r.key == "count") { val c = m.d.nodes.filter { it.type == r.node }.sumOf { m.replicas(it) }; return cmp(c.toDouble(), r) }; if (r.key == "exists") return m.d.nodes.any { it.type == r.node } == (r.value == "true"); val n = m.d.node(r.node) ?: return false; val v = m.s(n, r.key); return if (r.op == "=") v == r.value else cmp(v.toDouble(), r) }
    private fun cmp(v: Double, r: Rule) = when (r.op) { "<" -> v <= r.value.toDouble(); ">" -> v >= r.value.toDouble(); else -> v == r.value.toDouble() }
    companion object { fun parse(text: String): List<Mission> = text.split(Regex("(?m)^=== mission ")).drop(1).map { ch -> val ls = ch.trimEnd().lines(); val id = ls[0].trim(); val meta = HashMap<String, String>(); val multi = HashMap<String, MutableList<String>>(); var cur: StringBuilder? = null; val sec = HashMap<String, StringBuilder>()
        for (l in ls.drop(1)) { if (l == "[starter]" || l == "[solution]") { cur = StringBuilder(); sec[l] = cur; continue }; if (cur != null) cur.append(l).append('\n') else if (':' in l) { val k = l.substringBefore(':').trim(); val v = l.substringAfter(':').trim(); if (k in setOf("phase", "rule", "hint")) multi.getOrPut(k) { ArrayList() } += v else meta[k] = v } }
        fun need(k: String) = meta[k] ?: throw ParseError("mission $id has no $k")
        Mission(id, need("title"), need("strand").toInt(), need("level").toInt(), need("concept"), need("brief"), need("goal"), Load.parse(need("load")),
            multi["phase"]!!.map { p -> val f = p.split('|').map { it.trim() }; if (f.size != 5) throw ParseError("mission $id: phase needs name | seconds | faults | rps | goals"); Phase(f[0], f[1].toDouble(), f[2].split(',').filter { it.isNotBlank() }.map { Fault.parse(it) }, f[3].toDoubleOrNull(), f[4].split(',').map { g -> Goal(g.substringBefore('<').trim(), g.substringAfter('<').trim().toDouble()) }) },
            multi["rule"].orEmpty().map { r -> val (a, why) = r.split('|', limit = 2).map { it.trim() }; val x = Regex("""^([\w-]+)\.(\w+)\s*([<>=])\s*(\S+)$""").find(a) ?: throw ParseError("mission $id: bad rule $a"); val (n, k, op, v) = x.destructured; Rule(n, k, op, v, why) }, multi["hint"].orEmpty(), sec["[starter]"].toString(), sec["[solution]"].toString(), meta["covise"], need("debrief")) } }
}
