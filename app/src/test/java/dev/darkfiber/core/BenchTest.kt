package dev.darkfiber.core

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class BenchTest {
    private val root = System.getProperty("root") ?: "."
    private val cat = Catalog(File(root, "app/src/main/assets/content/covise.tsv").readText())
    private val short = Yaml.design(File(root, "tools/designs/shortlinks.yaml").readText(), cat)
    private fun run(d: Design, l: Load, secs: Int = 20, f: List<Fault> = emptyList()): Pair<Bench, List<Frame>> { val b = Bench(Model(d, cat), l); b.faults += f; b.run(3.0); b.frame(); b.resetTotals(); return b to List(secs) { b.run(4.0 + it); b.frame() } }
    private fun err(b: Bench) = b.totalFail.toDouble() / b.totalDone

    @Test fun readsCovisesOwnExample() { assertEquals(6, short.nodes.size); assertEquals(6, short.edges.size); assertEquals("consume", short.edges[4].config["mode"]); val again = Yaml.design(Yaml.write(short), cat); assertEquals(short, again)
        assertEquals(listOf("shared-database"), Lint.run(Model(short, cat)).map { it.code }) }
    @Test fun healthyWhenIdle() { val (b, f) = run(short, Load(rps = 40.0)); println("idle p50 ${b.total.p(.5)} p95 ${b.total.p(.95)} err ${err(b)} util ${f.last().nodes.mapValues { "%.2f".format(it.value.util) }}"); assertTrue(err(b) < .001); assertTrue(b.total.p(.95) < 60) }
    @Test fun predictionMatchesTheSimulation() { val l = Load(clients = 1000); val lim = Capacity.of(Model(short, cat), l); lim.forEach { println("${it.block}: ${it.rps.toInt()} = ${it.formula}") }; val cap = lim.first().rps
        val (a, fa) = run(short, l.copy(rps = cap * .8)); val (b, fb) = run(short, l.copy(rps = cap * 1.3)); println("cap $cap below: err ${err(a)} p95 ${a.total.p(.95)} backlog ${a.backlog()}; above: p95 ${b.total.p(.95)} backlog ${b.backlog()}"); assertTrue(a.backlog() < 60 && a.total.p(.95) < 250); assertTrue(b.backlog() > 100 || b.total.p(.95) > 400) }
    @Test fun rateLimitIsPerClient() { val (a, _) = run(short, Load(rps = 150.0, clients = 1)); val (b, _) = run(short, Load(rps = 150.0, clients = 50)); println("one client ${err(a)} many ${err(b)}"); assertTrue(err(a) > .1); assertTrue(err(b) < .01) }
    @Test fun aSecondReplicaSurvivesACrash() { val one = short.copy(nodes = short.nodes.map { if (it.id == "api") it.copy(config = mapOf("replicas" to "1")) else it }); val f = listOf(Fault("crash", "api", from = 5.0, until = 15.0)); val (a, _) = run(one, Load(rps = 40.0), f = f); val (b, _) = run(short, Load(rps = 40.0), f = f); println("1 replica ${err(a)}, 2 replicas ${err(b)}"); assertTrue(err(a) > .3); assertTrue(err(b) < .02) }
    @Test fun slowPartner() { val y = "version: 1\nname: s\nnodes:\n  gateway: { type: nginx }\n  api: { type: fastapi-service }\n  db: { type: postgres }\n  llm: { type: external-api, config: { mockLatencyMs: 50 } }\nedges:\n  - { from: gateway, to: api }\n  - { from: api, to: db }\n  - { from: api, to: llm, config: { timeoutMs: 5000 } }\n"; val d = Yaml.design(y, cat); val d2 = Yaml.design(y.replace("timeoutMs: 5000", "timeoutMs: 800, circuitBreaker: true"), cat); val f = listOf(Fault("latency", "api", "llm", 3000.0))
        val l = Load(rps = 30.0, extShare = .25); val (a, _) = run(d, l, f = f); val (b, _) = run(d2, l, f = f); println("slow partner p95 ${a.total.p(.95)} ${a.allCauses}; guarded ${b.total.p(.95)} ${b.allCauses}"); assertTrue(a.total.p(.95) > 3000); assertTrue(b.total.p(.95) < 100) }
    @Test fun aQueueAbsorbsAWorkerOutage() { val f = listOf(Fault("stop", "worker", from = 4.0, until = 12.0)); val (b, fr) = run(short, Load(rps = 60.0), 25, f); println("backlog ${fr.map { it.nodes["mq"]!!.queue }}"); assertTrue(err(b) < .001); assertTrue(fr.maxOf { it.nodes["mq"]!!.queue } > 60); assertTrue(fr.last().nodes["mq"]!!.queue < 20) }
    @Test fun fast() { val t = System.nanoTime(); run(short, Load(rps = 2000.0, clients = 1000), 20); val ms = (System.nanoTime() - t) / 1e6; println("20 s at 2000 rps simulated in ${ms.toInt()} ms"); assertTrue(ms < 5000) }
    @Test fun missionsFailAtFirstAndCanBeWon() { val f = File(root, "app/src/main/assets/content/missions.txt"); if (!f.exists()) return; val bad = ArrayList<String>()
        fun show(g: Grade) = g.phases.joinToString("; ") { p -> p.phase.name + " " + p.goals.joinToString { "${it.goal.metric}=${"%.3g".format(it.got)}${if (it.ok) "✓" else "✗"}" } + " " + p.causes.entries.take(2) } + g.rules.filter { !it.second }.joinToString { " rule ${it.first.node}.${it.first.key}" }
        for (m in Mission.parse(f.readText())) { val s = m.grade(Yaml.design(m.starter, cat), cat); val w = m.grade(Yaml.design(m.solution, cat), cat); val er = (Lint.run(Model(Yaml.design(m.solution, cat), cat))).filter { it.severity == "error" }.map { it.message }; println("${m.id}\n   start ${show(s)}\n   solve ${show(w)}"); if (s.passed) bad += "${m.id}: the starting design already passes"; if (!w.passed) bad += "${m.id}: the solution fails"; if (er.isNotEmpty()) bad += "${m.id}: $er" }
        assertTrue(bad.joinToString("\n"), bad.isEmpty()) }
}
