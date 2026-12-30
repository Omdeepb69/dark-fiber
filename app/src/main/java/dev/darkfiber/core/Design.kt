package dev.darkfiber.core

/** Covise's catalogue, exported from its source by tools/export-covise.mts. */
data class Setting(val key: String, val kind: String, val default: String, val min: Double?, val max: Double?, val options: List<String>, val title: String, val text: String, val group: String)
data class BlockType(val type: String, val label: String, val category: String, val tech: String, val serves: List<String>, val calls: List<String>, val defaultId: String, val entry: Boolean, val text: String,
    val settings: List<Setting>, val summary: String, val use: List<String>, val avoid: List<String>, val pitfalls: List<String>, val scaling: String)
data class Protocol(val id: String, val label: String, val style: String, val text: String, val settings: List<Setting>)

class Catalog(tsv: String) {
    val version: String; val blocks: List<BlockType>; val protocols: Map<String, Protocol>
    init {
        val rows = tsv.lines().filter { it.isNotEmpty() }.map { it.split('\t') }; version = rows[0][1]
        fun csv(s: String) = s.split(',').filter { it.isNotEmpty() }
        val bs = ArrayList<BlockType>(); val ps = LinkedHashMap<String, Protocol>(); var i = 1
        while (i < rows.size) { val h = rows[i++]; val s = ArrayList<Setting>(); val more = HashMap<String, MutableList<String>>()
            while (i < rows.size && rows[i][0] != "block" && rows[i][0] != "proto") { val r = rows[i++]; if (r[0] == "cfg") s += Setting(r[1], r[2], r[3], r[4].toDoubleOrNull(), r[5].toDoubleOrNull(), csv(r[6]), r[7].ifEmpty { r[1] }, r[8], r[9]) else more.getOrPut(r[0]) { ArrayList() } += r[1] }
            if (h[0] == "block") bs += BlockType(h[1], h[2], h[3], h[4], csv(h[5]), csv(h[6]), h[7], h[8] == "true", h[9], s, more["learn"]!![0], more["use"].orEmpty(), more["avoid"].orEmpty(), more["pitfall"].orEmpty(), more["scaling"]!![0])
            else ps[h[1]] = Protocol(h[1], h[2], h[3], h[4], s) }
        blocks = bs; protocols = ps
    }
    private val byType = blocks.associateBy { it.type }
    operator fun get(type: String) = byType[type]
    /** The way [a] can call [b], or null: the same rule as Covise's candidateProtocols. */
    fun protocol(a: String, b: String): String? { val f = byType[a] ?: return null; val t = byType[b] ?: return null; if (f.entry && t.category == "external") return null; return f.calls.firstOrNull { it in t.serves } }
}

data class BNode(val id: String, val type: String, val config: Map<String, String> = emptyMap(), val x: Float = 0f, val y: Float = 0f)
data class BEdge(val from: String, val to: String, val config: Map<String, String> = emptyMap())
data class Design(val name: String, val nodes: List<BNode>, val edges: List<BEdge>) {
    fun node(id: String) = nodes.firstOrNull { it.id == id }
    fun type(id: String) = node(id)?.type.orEmpty()
}
val BROKERS = setOf("rabbitmq", "kafka", "nats")
val SQL = setOf("postgres", "mysql", "postgres-replica", "pgbouncer")
val SERVICES = setOf("fastapi-service", "saga", "read-model", "websocket-service", "nextjs")

/** A design together with the catalogue, so that a missing setting reads as Covise's default. */
class Model(val d: Design, val cat: Catalog) {
    fun proto(e: BEdge) = cat.protocol(d.type(e.from), d.type(e.to))
    fun s(n: BNode, k: String): String = n.config[k] ?: cat[n.type]?.settings?.firstOrNull { it.key == k }?.default.orEmpty()
    fun i(n: BNode, k: String, or: Int = 1) = s(n, k).toDoubleOrNull()?.toInt() ?: or
    fun b(n: BNode, k: String) = s(n, k) == "true"
    fun s(e: BEdge, k: String): String = e.config[k] ?: cat.protocols[proto(e)]?.settings?.firstOrNull { it.key == k }?.default.orEmpty()
    fun i(e: BEdge, k: String, or: Int = 1) = s(e, k).toDoubleOrNull()?.toInt() ?: or
    fun replicas(n: BNode) = if (cat[n.type]?.settings?.any { it.key == "replicas" } == true) i(n, "replicas") else 1
    fun channel(e: BEdge) = when (d.type(e.to)) { "kafka" -> s(e, "topic"); "nats" -> s(e, "subject"); else -> s(e, "queue") }
    fun consumes(e: BEdge) = d.type(e.to) in BROKERS && s(e, "mode") == "consume"
    fun publishes(e: BEdge) = d.type(e.to) in BROKERS && s(e, "mode") != "consume"
}

data class Finding(val code: String, val severity: String, val message: String, val why: String, val node: String? = null)

/** Covise's design review: the rules that make sense for what can be drawn here, with the same codes. */
object Lint {
    fun run(m: Model): List<Finding> { val d = m.d; val o = ArrayList<Finding>(); val byId = d.nodes.associateBy { it.id }
        for (e in d.edges) if (m.proto(e) == null) o += Finding("incompatible-edge", "error", "${e.from} has no way to call ${e.to}.", "${m.cat[d.type(e.from)]?.label} speaks ${m.cat[d.type(e.from)]?.calls?.joinToString().orEmpty().ifEmpty { "nothing outbound" }}; ${m.cat[d.type(e.to)]?.label} serves ${m.cat[d.type(e.to)]?.serves?.joinToString().orEmpty().ifEmpty { "nothing" }}.", e.from)
        for (g in d.edges.filter { m.proto(it) in setOf("http", "ws") && m.cat[d.type(it.from)]?.entry == true }.groupBy { it.from to m.s(it, "path") }.values) if (g.size > 1) o += Finding("duplicate-route", "error", "${g[0].from} routes ${m.s(g[0], "path")} to ${g.joinToString(" and ") { it.to }}.", "Give each connection its own route prefix. For more of the same service, raise its replicas instead.", g[1].to)
        for (e in d.edges) { val c = m.channel(e); val kind = if (d.type(e.to) == "kafka") "topic" else if (d.type(e.to) == "nats") "subject" else "queue"
            if (m.publishes(e) && d.edges.none { it.to == e.to && m.consumes(it) && m.channel(it) == c }) o += Finding("no-consumer", "warning", "${e.from} publishes to $kind \"$c\" on ${e.to}, but nothing consumes it.", "Messages pile up until the broker runs out of memory or disk.", e.to)
            if (m.consumes(e) && d.edges.none { it.to == e.to && m.publishes(it) && m.channel(it) == c }) o += Finding("no-publisher", "warning", "${e.from} consumes \"$c\" on ${e.to}, but nothing publishes to it.", "The consumer waits forever.", e.from) }
        for (n in d.nodes) { val into = d.edges.filter { it.to == n.id }; val out = d.edges.filter { it.from == n.id }; val t = m.cat[n.type] ?: continue
            if (n.type == "worker" && out.none { m.consumes(it) }) o += Finding("idle-worker", "warning", "${n.id} has no input. Connect it to a queue, topic or subject in consume mode.", "A worker only acts on messages.", n.id)
            if ("http" in t.serves && t.category == "compute" && into.isEmpty()) o += Finding("unreachable", "info", "Nothing calls ${n.id}. Route traffic to it from a gateway or another service.", "A service nobody calls does no work.", n.id)
            if ("http" in t.serves && t.category != "external" && !t.entry && into.any { m.proto(it) == "http" } && m.replicas(n) == 1) o += Finding("single-replica", "info", "${n.id} runs one replica: a crash or deploy takes it offline.", "Run at least two replicas behind the gateway so one can restart while the other serves traffic.", n.id)
            if (t.category == "external" && into.isEmpty()) o += Finding("external-unused", "info", "Nothing calls ${n.id}.", "Connect the service or worker that calls this API.", n.id)
            for (e in out) if (d.type(e.to) == "external-api" && n.type == "fastapi-service") o += Finding("external-in-request-path", "info", "Requests to ${n.id} that call ${e.to} wait for it: its latency and outages become yours.", "Keep the timeout short (${m.s(e, "timeoutMs")} ms now), ${if (m.s(e, "circuitBreaker") == "true") "" else "turn on the circuit breaker, "}or publish a job and let a worker call it.", n.id)
            for (e in out) if (m.publishes(e) && m.s(e, "delivery") == "outbox" && out.none { d.type(it.to) in setOf("postgres", "pgbouncer") }) o += Finding("outbox-needs-database", "error", "${n.id} uses outbox delivery but has no database connection with migrations to keep the outbox in.", "The outbox is a table written in the same transaction as your data.", n.id)
            if (n.type == "postgres-replica" && out.none { d.type(it.to) == "postgres" }) o += Finding("replica-without-primary", "error", "${n.id} has no PostgreSQL primary to copy.", "Connect the replica to the primary it streams from.", n.id)
            if (n.type == "pgbouncer" && out.none { "sql" in m.cat[d.type(it.to)]?.serves.orEmpty() }) o += Finding("pooler-without-database", "error", "${n.id} has no database behind it.", "Connect the pooler to the database.", n.id)
            if (n.type == "websocket-service" && m.replicas(n) > 1 && out.none { d.type(it.to) == "redis" }) o += Finding("websocket-no-fanout", "warning", "${n.id} has ${m.replicas(n)} replicas and no Redis: a message sent on one replica never reaches the sockets on the others.", "Redis pub/sub carries each message to every replica.", n.id) }
        if (d.nodes.isNotEmpty() && d.nodes.none { m.cat[it.type]?.entry == true }) o += Finding("no-entrypoint", "info", "No gateway: nothing in this system is reachable from outside Docker.", "Add an Nginx gateway as the public door.")
        for (db in d.nodes.filter { "sql" in m.cat[it.type]?.serves.orEmpty() }) { var total = 0; val parts = ArrayList<String>()
            for (e in d.edges.filter { it.to == db.id }) { val c = byId[e.from] ?: continue; if (c.type == "postgres-replica") continue
                if (c.type == "pgbouncer") { total += m.i(c, "poolSize", 20); parts += "${c.id}: ${m.i(c, "poolSize", 20)} pooled"; continue }
                val procs = m.replicas(c) * (m.s(c, "processes").toIntOrNull() ?: 1); val p = m.i(e, "poolSize", 5); total += 2 * p * procs; parts += "${c.id}: ($p pool + $p overflow) × $procs process${if (procs == 1) "" else "es"}" }
            val limit = if (db.type == "postgres-replica") d.edges.firstOrNull { it.from == db.id }?.let { byId[it.to] } ?: db else db
            val max = if (db.type == "pgbouncer") m.i(db, "maxClientConnections", 1000) else m.i(limit, "maxConnections", 100)
            if (total > max * .8) o += Finding("connection-budget", if (total > max) "error" else "warning", "${db.id} may need $total ${if (db.type == "pgbouncer") "client " else ""}connections but allows $max.", parts.joinToString("; ") + ". Each process keeps its own pool, so scaling replicas multiplies connections. Lower pool sizes, raise max_connections, or put PgBouncer in front.", db.id) }
        fun clients(id: String, seen: MutableSet<String>): List<String> { if (!seen.add(id)) return emptyList(); return d.edges.filter { it.to == id && m.proto(it) == "sql" }.flatMap { if (d.type(it.from) in setOf("pgbouncer", "postgres-replica")) clients(it.from, seen) else listOf(it.from) } }
        for (db in d.nodes.filter { it.type == "postgres" }) { val c = clients(db.id, HashSet()).distinct(); if (c.size > 1) o += Finding("shared-database", "info", "${c.joinToString(", ")} share the database ${db.id}.", "Simple and transactional, but it couples the services: a schema change in one can break the other. Fine inside one team; split it when ownership splits.", db.id) }
        val next = d.edges.filter { m.proto(it) == "http" && d.type(it.from) != "saga" }.groupBy({ it.from }, { it.to }); val seen = HashSet<String>()
        fun walk(id: String, path: List<String>) { for (to in next[id].orEmpty()) { if (to in path) { val c = (path.drop(path.indexOf(to)) + to).joinToString(" → "); if (seen.add(c)) o += Finding("sync-cycle", "warning", "Synchronous call cycle: $c.", "Under load each hop waits on the next. A cycle can exhaust every worker in the loop, and retries amplify it.", to); continue }
            val ch = path + to; if (ch.size > 4 && seen.add(ch.joinToString())) o += Finding("deep-sync-chain", "warning", "${ch.size - 1} synchronous hops: ${ch.joinToString(" → ")}.", "Latencies add up and availability multiplies down. Move work that does not need an immediate answer onto a queue.", to); walk(to, ch) } }
        for (id in next.keys) walk(id, listOf(id))
        return o.sortedBy { listOf("error", "warning", "info").indexOf(it.severity) } }
}

/** Reads and writes Covise's system.yaml: nested maps, lists, {flow: maps}, scalars and comments. */
object Yaml {
    fun write(d: Design): String { val b = StringBuilder("version: 1\nname: ${d.name}\nnodes:\n")
        fun v(s: String) = if (s == "true" || s == "false" || s.toDoubleOrNull() != null || Regex("^[A-Za-z][A-Za-z0-9_.-]*$").matches(s)) s else "\"" + s.replace("\"", "\\\"") + "\""
        fun cfg(c: Map<String, String>, pad: String) { if (c.isNotEmpty()) { b.append("${pad}config:\n"); c.forEach { (k, x) -> b.append("$pad  $k: ${v(x)}\n") } } }
        for (n in d.nodes) { b.append("  ${n.id}:\n    type: ${n.type}\n"); cfg(n.config, "    ") }
        b.append(if (d.edges.isEmpty()) "edges: []\n" else "edges:\n"); for (e in d.edges) { b.append("  - from: ${e.from}\n    to: ${e.to}\n"); cfg(e.config, "    ") }
        b.append("layout:\n"); for (n in d.nodes) b.append("  ${n.id}: { x: ${(n.x * 280).toInt()}, y: ${(n.y * 150).toInt()} }\n"); return b.toString() }

    private class L(val ind: Int, val t: String)
    fun parse(text: String): Map<String, Any?> { val ls = text.lines().mapNotNull { r -> var q: Char? = null; var cut = r.length; for ((i, c) in r.withIndex()) { if (q != null) { if (c == q) q = null } else if (c == '"' || c == '\'') q = c else if (c == '#' && (i == 0 || r[i - 1] == ' ')) { cut = i; break } }; val s = r.take(cut).trimEnd(); if (s.isBlank()) null else L(s.length - s.trimStart().length, s.trim()) }
        var i = 0
        fun flow(s: String): Any? { var p = 0; fun ws() { while (p < s.length && s[p] == ' ') p++ }
            fun scalar(stop: String): String { ws(); if (p < s.length && (s[p] == '"' || s[p] == '\'')) { val q = s[p++]; val a = p; while (p < s.length && s[p] != q) p++; return s.substring(a, p++).also { ws() } }; val a = p; while (p < s.length && s[p] !in stop) p++; return s.substring(a, p).trim() }
            fun value(): Any? { ws(); return when (s.getOrNull(p)) { '{' -> { p++; val m = LinkedHashMap<String, Any?>(); while (true) { ws(); if (p >= s.length) error("a { is never closed"); if (s[p] == '}') { p++; break }; if (s[p] == ',') { p++; continue }; val k = scalar(":"); if (p >= s.length) error("expected ':' in $s"); p++; m[k] = value() }; m }
                '[' -> { p++; val l = ArrayList<Any?>(); while (true) { ws(); if (p >= s.length) error("a [ is never closed"); if (s[p] == ']') { p++; break }; if (s[p] == ',') { p++; continue }; l += value() }; l }
                else -> scalar(",}]") } }
            return value() }
        fun value(s: String): Any? = if (s.startsWith("{") || s.startsWith("[")) flow(s) else if (s.length > 1 && (s[0] == '"' || s[0] == '\'') && s.last() == s[0]) s.substring(1, s.length - 1) else s
        fun node(ind: Int): Any? { if (i >= ls.size) return null
            if (ls[i].t.startsWith("- ")) { val o = ArrayList<Any?>(); while (i < ls.size && ls[i].ind == ind && ls[i].t.startsWith("- ")) { val rest = ls[i].t.drop(2).trim(); if (rest.startsWith("{") || ':' !in rest) { o += value(rest); i++ } else { val m = LinkedHashMap<String, Any?>(); val pad = ind + 2; fun kv(t: String) { val k = t.substringBefore(':').trim(); val v = t.substringAfter(':').trim(); i++; m[k] = if (v.isEmpty()) (if (i < ls.size && ls[i].ind > pad) node(ls[i].ind) else null) else value(v) }; kv(rest); while (i < ls.size && ls[i].ind == pad && !ls[i].t.startsWith("- ")) kv(ls[i].t); o += m } }; return o }
            val m = LinkedHashMap<String, Any?>(); while (i < ls.size && ls[i].ind == ind && !ls[i].t.startsWith("- ")) { val t = ls[i].t; if (':' !in t) error("line \"$t\" has no ':'"); val k = t.substringBefore(':').trim().trim('"'); val v = t.substringAfter(':').trim(); i++; m[k] = if (v.isEmpty()) (if (i < ls.size && (ls[i].ind > ind || ls[i].ind == ind && ls[i].t.startsWith("- "))) node(ls[i].ind) else null) else value(v) }; return m }
        @Suppress("UNCHECKED_CAST") return (node(ls.firstOrNull()?.ind ?: 0) as? Map<String, Any?> ?: emptyMap()).also { if (i < ls.size) error("cannot read the line \"${ls[i].t}\"") } }

    /** Throws IllegalStateException with a readable reason when the text is not a design. */
    fun design(text: String, cat: Catalog): Design { val m = parse(text); fun map(x: Any?) = (x as? Map<*, *>).orEmpty().entries.associate { it.key.toString() to it.value }
        fun cfg(x: Any?) = map(x).filterValues { it != null && it !is Map<*, *> && it !is List<*> }.mapValues { it.value.toString() }
        val lay = map(m["layout"]); val nodes = map(m["nodes"]).entries.map { (id, v) -> val n = map(v); val ty = n["type"]?.toString() ?: error("$id has no type"); if (cat[ty] == null) error("$id: Covise has no block of type \"$ty\""); val p = map(lay[id]); BNode(id, ty, cfg(n["config"]), (p["x"]?.toString()?.toFloatOrNull() ?: Float.NaN) / 280, (p["y"]?.toString()?.toFloatOrNull() ?: Float.NaN) / 150) }
        if (nodes.isEmpty()) error("this file has no nodes"); val ids = nodes.map { it.id }.toSet()
        val edges = (m["edges"] as? List<*>).orEmpty().map { e -> val x = map(e); val f = x["from"].toString(); val t = x["to"].toString(); if (f !in ids || t !in ids) error("the connection $f → $t names a block that does not exist"); BEdge(f, t, cfg(x["config"])) }
        val d = Design(m["name"]?.toString() ?: "system", nodes, edges); return Layout.fix(d) }
}

/** Places blocks top to bottom by how far they are from the entry, on a grid that fits a phone: x 0..2, y 0.. */
object Layout {
    fun fix(d: Design): Design { val ok = d.nodes.all { it.x.isFinite() && it.y.isFinite() } && d.nodes.map { it.x to it.y }.distinct().size == d.nodes.size && d.nodes.all { it.x in 0f..2.01f && it.y in 0f..9f }; return if (ok) d else auto(d) }
    fun auto(d: Design): Design { val depth = HashMap<String, Int>(); val into = d.edges.groupBy { it.to }
        // A consumer sits below its broker although the connection points the other way.
        fun flows(e: BEdge) = if (d.type(e.to) in BROKERS && e.config["mode"] == "consume") e.to to e.from else e.from to e.to
        val fl = d.edges.map(::flows); fun dep(id: String, seen: Set<String>): Int = depth.getOrPut(id) { fl.filter { it.second == id && it.first !in seen && it.first != id }.maxOfOrNull { dep(it.first, seen + id) + 1 } ?: 0 }
        d.nodes.forEach { dep(it.id, emptySet()) }; val rows = d.nodes.groupBy { depth[it.id]!! }.toSortedMap(); val pos = HashMap<String, Pair<Float, Float>>(); var y = 0
        for ((_, ns) in rows) for (c in ns.chunked(3)) { c.forEachIndexed { i, n -> pos[n.id] = (when (c.size) { 1 -> 1f; 2 -> if (i == 0) .5f else 1.5f; else -> i.toFloat() }) to y.toFloat() }; y++ }
        return d.copy(nodes = d.nodes.map { it.copy(x = pos[it.id]!!.first, y = pos[it.id]!!.second) }) }
}

/** The rules of a `::check` block. Each one is "block type [how many]", "link from to", "set type key least" or "clean". */
object DesignCheck {
    fun holds(rule: String, d: Design, cat: Catalog): Boolean { val p = rule.split(' '); val m = Model(d, cat); return when (p[0]) {
        "block" -> d.nodes.count { it.type == p[1] } >= (p.getOrNull(2)?.toInt() ?: 1)
        "link" -> d.edges.any { d.type(it.from) == p[1] && d.type(it.to) == p[2] }
        "set" -> d.nodes.any { it.type == p[1] && (m.i(it, p[2]) >= p[3].toInt()) }
        "clean" -> Lint.run(m).none { it.severity == "error" }
        else -> error("unknown rule $rule") } }
}
