/** One design being run: the simulated system, Covise's live store that watches it, and the tools that push it. */
import { registry } from "@covise/blocks";
import { normalize, parseSystem, type HostMessage, type NormalizedSystem } from "@covise/core";
import { LiveStore } from "@covise/live/src/store";
import { validateFault, type FaultRequest } from "@covise/chaos/src/faults";
import { estimateCapacity, agrees, type Estimate } from "@covise/load/src/capacity";
import { benchmark, judge, type BenchmarkResult, type Step, type StepResult } from "@covise/load/src/controller";
import { checkRules, gradePhase, scoreOf, type Challenge, type Grade } from "@covise/load/src/challenges";
import type { Scenario } from "@covise/load/src/scenario";
import { entriesOf, filesOf, routesOf, type Entry } from "./routes";
import { COST, World, type Fault, type Req, type Res } from "./world";
import { Sim, type Proc } from "./kernel";

export function systemOf(text: string): NormalizedSystem | undefined { const p = parseSystem(text); return p.ok ? normalize(p.model, registry) : undefined; }
const WORDS = ["Red kettle", "Oak shelf", "Wool socks", "Tin whistle", "Glass jar", "Brass key", "Clay pot", "Canvas bag"];
/** A request for a route, with believable values filled in. */
export function example(e: Entry, r: () => number = Math.random): Req {
  const name = WORDS[Math.floor(r() * WORDS.length)]!; const path = e.path.replace("{item_id}", String(1 + Math.floor(r() ** 2 * 12))).replace("{key}", "note.txt").replace("{user}", r() < 0.5 ? "ada" : "lin").replace("{room}", "lobby").replace("{saga_id}", "latest").replace("q=", "q=ketle").replace("to=", "to=kettle");
  const k = e.route.kind; const body = k === "item.create" || k === "form" || k === "saga.start" || k === "vector.add" ? { name } : k === "file.put" ? { text: "Hello from my phone" } : k === "event" ? { type: "clicked", name } : k === "mongo.put" ? { city: "Pune", likes: ["tea"] } : k === "search.index" ? { title: name } : k === "cql.add" ? { what: "opened the app" } : k === "ws" ? { text: "Hello, everyone" } : undefined;
  return { method: e.method, path, ...(body ? { body } : {}), ...(k === "me" ? { headers: { Authorization: "Bearer demo" } } : {}), ...(k === "ws" ? { client: ["ada", "lin", "sam", "noor"][Math.floor(r() * 4)] } : {}) };
}
const WEIGHT: Record<string, number> = { "item.get": 8, "item.list": 3, "item.create": 2, "item.delete": 0, index: 0.3, page: 4, form: 1, "file.put": 0.7, "file.get": 0.7, upstream: 1, event: 3, "search.find": 2, "search.index": 0.6, "mongo.get": 2, "mongo.put": 0.6, "cql.get": 1.5, "cql.add": 2, "vector.find": 1.5, "vector.add": 0.4, "redis.incr": 2, "replica.list": 1.5, ws: 1, me: 1, "saga.start": 0.8, "saga.get": 0.3, "view.list": 3, "view.stats": 2, "view.status": 0.2, "view.rebuild": 0, external: 0.5 };

export interface Step2 { /** When its span began. */ from0: number; node: string; spanId: string; from: string; to: string; edge?: string; error: boolean; text: string; at: number; back: boolean; detail: string }
export class Session {
  world: World; readonly store = new LiveStore(); private timer?: ReturnType<typeof setInterval>; private last = 0; rate = 0; private debt = 0; viewAt: number | null = null; private lastMetrics = 0; private paused = false; readonly entries: Entry[];
  constructor(readonly text: string, readonly system: NormalizedSystem, private send: (m: HostMessage) => void, seed = Date.now() % 1e9) {
    const now = Date.now(); this.store.setSystem(system); this.store.running = true; this.store.reset(now);
    this.world = new World(system, filesOf(text).files, now, { seed, log: (e) => this.store.ingestLog(e), docker: (e) => this.store.ingestDockerEvent(e) }); this.entries = this.world.entries;
  }
  start(rate: number): void { this.rate = rate; this.last = Date.now(); this.store.ingestContainers(this.world.containers()); this.send({ type: "liveFeed", reset: true, traces: [], logs: [], events: [] }); this.timer = setInterval(() => this.beat(), 100); this.publish(); }
  stop(): void { clearInterval(this.timer); this.world.stop(); this.store.running = false; this.send({ type: "live", snapshot: null }); }
  /** While nobody looks, time stands still in here. */
  hold(on: boolean): void { this.paused = on; if (!on) this.last = Date.now(); }
  private beat(): void {
    if (this.paused) return; const now = Date.now(); const dt = Math.min(1000, now - this.last); this.last = now; if (this.rate > 0) { this.debt += (this.rate * dt) / 1000; while (this.debt >= 1) { this.debt--; const e = this.pick(); if (e) this.world.sim.at(now - dt + Math.random() * dt, () => this.world.send({ ...example(e), client: e.method === "WS" ? example(e).client : `10.0.0.${1 + Math.floor(Math.random() * 40)}` }, undefined, e.via)); } }
    this.world.sim.run(now, 60_000); this.drain(now); if (now - this.lastMetrics > 1000) { this.lastMetrics = now; this.store.ingestMetrics(this.world.metrics(), now); this.store.ingestContainers(this.world.containers(), now); this.publish(); }
  }
  private pick(): Entry | undefined { const w = this.entries.map((e) => WEIGHT[e.route.kind] ?? 1); let x = Math.random() * w.reduce((a, b) => a + b, 0); return this.entries.find((_, i) => (x -= w[i]!) < 0); }
  private drain(now: number): void { if (this.world.spans.length) { this.store.ingestSpans(this.world.spans, now); this.world.spans = []; } }
  publish(): void { this.store.tick(); this.send({ type: "live", snapshot: this.viewAt === null ? this.store.snapshot() : this.store.snapshot(this.viewAt, false) }); const traces = this.store.drainTraces(); const logs = this.store.drainLogs(); const events = this.store.drainEvents(); if (traces.length || logs.length || events.length) this.send({ type: "liveFeed", traces, logs, events }); }
  request(req: Req, via: string | undefined, done: (r: Res, trace: string, ms: number) => void): void { this.world.send({ client: "you", ...req }, (r, t, ms) => { this.drain(Date.now()); this.publish(); done(r, t, ms); }, via); }
  trace(id: string): void { this.drain(Date.now()); this.send({ type: "trace", traceId: id, spans: this.store.trace(id) ?? null }); }
  /** Checked by Covise's own rules. Throws with the reason when it cannot be done. */
  break(req: FaultRequest): Fault { const v = validateFault(this.system, req, this.world.faults.map((f) => ({ ...f, summary: "", startedAt: 0, expiresAt: f.until, containers: [], by: 0 }))); const now = this.world.sim.now; const f: Fault = { id: `f${now}${Math.random()}`, kind: v.kind, node: v.node, from: v.from, to: v.to, ms: v.ms, jitterMs: v.jitterMs, percent: v.percent, until: now + v.seconds * 1000 }; this.notes.set(f.id, v.summary); this.world.inject(f); this.tell(); this.world.sim.at(f.until + 5, () => this.tell()); return f; }
  /** The story of one request: what happens, in order, with the hop each step takes on the diagram. */
  story(id: string): Step2[] { this.drain(Date.now()); const spans = this.store.trace(id) ?? []; const t0 = Math.min(...spans.map((s) => s.start)); const out: Step2[] = []; for (const s of spans) { const base = { from0: s.start, node: s.node, spanId: s.spanId, error: s.error, from: s.hop?.from ?? s.node, to: s.hop?.to ?? s.node, edge: s.hop?.edge }; if (s.attributes.what) out.push({ ...base, error: s.error && !s.attributes.back, text: String(s.attributes.what), at: s.start - t0, back: false, detail: String(s.attributes["db.statement"] ?? "") }); if (s.attributes.back) out.push({ ...base, text: String(s.attributes.back), at: s.start + s.durationMs - t0, back: true, detail: "" }); } return out.sort((a, b) => a.at - b.at || Number(a.back) - Number(b.back) || (a.back ? b.from0 - a.from0 : 0)); }
  private notes = new Map<string, string>();
  heal(): void { for (const f of [...this.world.faults]) this.world.clear(f.id); this.tell(); }
  private tell(): void { this.store.setFaults(this.world.faults.map((f) => ({ id: f.id, kind: f.kind, node: f.node, from: f.from, to: f.to, edge: f.from ? `e${this.system.edges.findIndex((e) => e.from === f.from && e.to === f.to)}` : undefined, summary: this.notes.get(f.id) ?? "", startedAt: Date.now(), expiresAt: f.until }))); this.store.ingestContainers(this.world.containers()); this.publish(); }
}

// -------------------------------------------------------------------- measuring, faster than real time
export interface Mix { name: string; entries: { e: Entry; weight: number }[] }
/** What a load test may send: everything together, or one route. Partners are left out of the everyday mix, as Covise does. */
export function mixes(text: string): Mix[] { const s = systemOf(text); if (!s) return []; const all = entriesOf(s, routesOf(s, filesOf(text).files)).filter((e) => e.method !== "WS" && !["item.delete", "view.rebuild", "me", "external"].includes(e.route.kind)); const every = all.filter((e) => e.route.kind !== "upstream").map((e) => ({ e, weight: WEIGHT[e.route.kind] ?? 1 })); const reads = all.filter((e) => e.method === "GET" && !/[{?]/.test(e.path) && e.route.kind !== "upstream").map((e) => ({ e, weight: 1 })); return [{ name: "Everyday mix", entries: every }, ...(reads.length > 1 ? [{ name: "Only simple reads", entries: reads }] : []), ...all.map((e) => ({ name: `${e.method} ${e.path}`, entries: [{ e, weight: 1 }] }))].filter((m) => m.entries.length); }
const LIMITS = { p95Ms: 500, errorRate: 0.01 };
const rest = () => new Promise<void>((r) => setTimeout(r, 0));
const q = (a: number[], p: number) => (a.length ? a[Math.min(a.length - 1, Math.floor(a.length * p))]! : 0);

async function step(w: World, mix: Mix, rate: number, warm: number, measure: number, client: string | undefined, stop: () => boolean, tick?: () => void): Promise<StepResult> {
  const t0 = w.sim.now; const from = t0 + warm * 1000; const to = from + measure * 1000; const total = mix.entries.reduce((a, x) => a + x.weight, 0); let x = 7; const rnd = () => ((x = (x * 16807) % 2147483647) - 1) / 2147483646; const all: { ms: number; status: number; name: string }[] = []; let open = 0, dropped = 0, done = 0; const cap = Math.min(1000, Math.max(50, rate * 2)); let sawBacklog: Record<string, number> = {};
  const next = (t: number) => { if (t >= to) return; w.sim.at(t, () => { next(t + 1000 / rate); let r = rnd() * total; const p = mix.entries.find((m) => (r -= m.weight) < 0) ?? mix.entries[0]!; const measured = w.sim.now >= from; if (open >= cap) { if (measured) dropped++; return; } open++; w.send({ ...example(p.e, rnd), client: client ?? `10.0.${Math.floor(rnd() * 4)}.${Math.floor(rnd() * 250)}` }, (res, _t, ms) => { open--; if (w.sim.now >= from && w.sim.now < to) done++; if (measured) all.push({ ms, status: res.status, name: `${p.e.method} ${p.e.path}` }); }, p.e.via); }); };
  next(t0 + 1); w.sim.at(from, () => (sawBacklog = w.backlog())); for (let t = t0 + 500; t <= to; t += 500) { while (!w.sim.run(t, 20_000)) await rest(); if (stop()) break; tick?.(); if (t % 2000 < 500) await rest(); }
  const end = w.backlog(); const growing = Object.keys(end).filter((k) => end[k]! > (sawBacklog[k] ?? 0) + Math.max(10, rate * 0.05 * measure * 0.4)); while (!w.sim.run(to + 6000, 20_000)) await rest();
  const sum = (l: typeof all) => { const s = l.filter((r) => r.status).map((r) => r.ms).sort((a, b) => a - b); return { count: l.length, p50: q(s, 0.5), p95: q(s, 0.95), p99: q(s, 0.99), errorRate: l.length ? l.filter((r) => r.status >= 400 || !r.status).length / l.length : 0 }; };
  const by: NonNullable<StepResult["byRequest"]> = {}; for (const m of new Set(all.map((r) => r.name))) by[m] = sum(all.filter((r) => r.name === m)); const lost = Math.round(rate * measure) - dropped - all.length;
  return { rate, achieved: done / measure, ...sum(all), rateLimited: all.filter((r) => r.status === 429).length, serverErrors: all.filter((r) => r.status >= 500).length, clientErrors: all.filter((r) => r.status >= 400 && r.status < 500 && r.status !== 429).length, noResponse: all.filter((r) => !r.status).length + Math.max(0, lost > rate * 0.05 ? lost : 0), dropped, maxInFlight: cap, byRequest: by, measureSeconds: measure, ...(growing.length ? { backlogGrowing: growing } : {}) };
}
function fresh(text: string, o: ConstructorParameters<typeof World>[3] = {}): World { const s = systemOf(text)!; return new World(s, filesOf(text).files, 1_000_000_000, { seed: 11, trace: false, ...o }); }

/** Covise's prediction: a light load first, to learn what one request costs, then a formula for every limit. */
export async function predict(text: string, mix: Mix): Promise<Estimate> {
  const system = systemOf(text)!; const store = new LiveStore({ windowSec: 20 }); store.setSystem(system); store.running = true; store.reset(1_000_000_000); const w = fresh(text, { trace: true }); w.sim.run(w.sim.now + 1500); const rate = 8; const cpu0 = new Map(system.nodes.map((n) => [n.id, w.cpuUsed(n.id)])); const t0 = w.sim.now;
  await step(w, mix, rate, 2, 20, undefined, () => false, () => { store.ingestSpans(w.spans, w.sim.now); w.spans = []; }); store.ingestSpans(w.spans, w.sim.now); const secs = 22; const busy = Object.fromEntries(system.nodes.map((n) => [n.id, { cpu: ((w.cpuUsed(n.id) - cpu0.get(n.id)!) / (secs * 1000)) * 100, containers: Number((n.config as any).replicas ?? 1) }]));
  const scenario: Scenario = { target: mix.entries[0]!.e.via ?? mix.entries[0]!.e.route.service, baseUrl: "", skipped: [], source: "derived", requests: mix.entries.map(({ e, weight }) => ({ name: `${e.method} ${e.path}`, method: e.method, path: e.path, weight, served: { service: e.route.service, route: `${e.route.method} ${e.route.path.split("?")[0]}`, reaches: e.route.uses.map((i) => system.edges[i]!.to) } })) };
  return estimateCapacity(system, scenario, store.snapshot(t0 + 22_000, true, 20), undefined, { rate, busy });
}
/** Covise's staircase: steps at fixed rates until one fails, then a few in between. */
export function measure(text: string, mix: Mix, onStep: (s: Step) => void, cancelled: () => boolean): Promise<BenchmarkResult> { return benchmark({ start: 10, max: 1500, growth: 2, refine: 3, limits: LIMITS, cancelled, onStep, runStep: (rate) => { const w = fresh(text); w.sim.run(w.sim.now + 1500); return step(w, mix, rate, 5, 12, "10.0.0.7", cancelled); } }); }
export { agrees, judge };

export async function grade(c: Challenge, text: string, onPhase: (name: string) => void): Promise<Grade | string> {
  const system = systemOf(text); const f = filesOf(text); if (!system || !f.ok) return f.errors[0] ?? "The design has an error. Fix it first."; const w = fresh(text); w.sim.run(w.sim.now + 1500); const rules = checkRules(c, system);
  const entries = c.requests.map((r) => ({ e: w.entries.find((x) => x.via === c.target && x.method === r.method && x.path.replace(/\/$/, "") === r.path), weight: r.weight, r })); const lost = entries.find((x) => !x.e); if (lost) return `Nothing answers ${lost.r.method} ${lost.r.path} through ${c.target} any more. The challenge needs that route.`;
  const mix: Mix = { name: c.title, entries: entries.map((x) => ({ e: x.e!, weight: x.weight })) }; const phases = []; let i = 0; onPhase("warming up"); await step(w, mix, c.rate, 0, 3, "10.0.0.7", () => false);
  for (const p of c.phases) { onPhase(p.name); if (p.fault) { let v; try { v = validateFault(system, { ...p.fault, seconds: p.seconds }); } catch (x) { return (x as Error).message; } w.inject({ id: `p${i++}`, kind: v.kind, node: v.node, from: v.from, to: v.to, ms: v.ms, jitterMs: v.jitterMs, percent: v.percent, until: w.sim.now + p.seconds * 1000 }); phases.push(gradePhase(p, await step(w, mix, c.rate, 0, p.seconds, "10.0.0.7", () => false), v.summary)); } else phases.push(gradePhase(p, await step(w, mix, c.rate, 0, p.seconds, "10.0.0.7", () => false))); }
  return { challenge: c.id, title: c.title, startedAt: new Date().toISOString(), passed: phases.every((p) => p.passed) && rules.every((r) => r.passed), score: scoreOf(phases, rules), phases, rules, outcome: "graded" };
}
export { COST, Sim, type Proc };
