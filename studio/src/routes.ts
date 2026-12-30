/**
 * What a design's services answer. Routes are read from the code Covise generates for the design, so the simulator
 * serves what the real system would. Connections the starter code leaves unused get an example route, marked as such.
 */
import type { NormalizedEdge, NormalizedNode, NormalizedSystem } from "@covise/core";
import { generate } from "@covise/codegen/src/generate";
import { pythonSymbols } from "@covise/codegen/src/python/symbols";
import type { GeneratedFile } from "@covise/codegen/src/types";
import { registry } from "@covise/blocks";
import { parseSystem } from "@covise/core";

export interface Route { service: string; method: string; path: string; /** Connections its code uses. */ uses: number[]; /** Written for this simulator, not by Covise's generator. */ example?: string; outbox?: boolean; kind: string }
/** A route as a client outside sees it. */
export interface Entry { via?: string; method: string; path: string; route: Route }

export const conf = <T = any>(n: { config: unknown }): T => n.config as T;
export const consumes = (e: NormalizedEdge) => (e.config as { mode?: string }).mode === "consume";
export const channel = (e: NormalizedEdge) => { const c = e.config as { queue?: string; topic?: string; subject?: string }; return c.queue ?? c.topic ?? c.subject ?? ""; };
export const BROKERS = new Set(["rabbitmq", "kafka", "nats"]);
export const SQL = new Set(["postgres", "mysql", "postgres-replica", "pgbouncer"]);

export function filesOf(text: string): { ok: boolean; files: GeneratedFile[]; errors: string[] } {
  const p = parseSystem(text); if (!p.ok) return { ok: false, files: [], errors: [p.error] };
  const r = generate(p.model, registry); return { ok: r.ok, files: r.files, errors: r.diagnostics.filter((d) => d.severity === "error").map((d) => d.message) };
}

/** The database a saga or a read model keeps its own state in: as in the generated code, never a replica. */
export const homeOf = (system: NormalizedSystem, id: string) => system.edges.filter((e) => e.from === id && e.protocol === "sql" && system.nodes.find((n) => n.id === e.to)?.type !== "postgres-replica" && (e.config as any).migrations !== false).sort((a, b) => a.to.localeCompare(b.to))[0];

export function routesOf(system: NormalizedSystem, files: GeneratedFile[]): Route[] {
  const out: Route[] = []; const type = (id: string) => system.nodes.find((n) => n.id === id)?.type ?? ""; const symbols = pythonSymbols(system);
  for (const n of system.nodes) {
    const outs = system.edges.filter((e) => e.from === n.id); const own = homeOf(system, n.id); const home = own ? [own] : []; const add = (method: string, path: string, uses: NormalizedEdge[], kind: string, example?: string) => out.push({ service: n.id, method, path, uses: uses.map((e) => e.index), kind, ...(example ? { example } : {}) });
    if (n.type === "nextjs") { const api = outs.filter((e) => ["fastapi-service", "read-model"].includes(type(e.to))); add("GET", "/", api, "page"); if (api.length) add("POST", "/", api, "form"); continue; }
    if (n.type === "saga") { add("POST", "/sagas/example", outs, "saga.start"); add("GET", "/sagas/{saga_id}", home, "saga.get"); continue; }
    if (n.type === "websocket-service") { add("GET", "/", [], "index"); add("WS", "/ws/{room}", outs.filter((e) => e.protocol === "redis"), "ws"); continue; }
    if (n.type === "read-model") { const db = home; add("GET", "/items", db, "view.list"); add("GET", "/stats", db, "view.stats"); add("GET", "/projection/status", db, "view.status"); add("POST", "/projection/rebuild", db, "view.rebuild"); continue; }
    if (n.type !== "fastapi-service") continue;
    const code = files.find((f) => f.path === `services/${n.id}/app/routes.py`)?.content ?? "";
    const names = symbols.find((s) => s.id === n.id)?.symbols ?? [];
    for (const m of code.matchAll(/^@router\.(get|post|put|delete)\("([^"]+)"[^\n]*\)\n([\s\S]*?)(?=^@router\.|(?![\s\S]))/gm)) {
      const body = m[3]!; const uses = new Set<number>();
      for (const s of names) { const short = s.name.split(".").at(-1)!; if (new RegExp(`(?<![\\w.])${short}\\b`).test(body)) s.edges.forEach((i) => uses.add(i)); }
      const method = m[1]!.toUpperCase(); const path = m[2]!;
      const kind = path === "/" ? "index" : path === "/items" ? (method === "POST" ? "item.create" : "item.list") : path === "/items/{item_id}" ? (method === "DELETE" ? "item.delete" : "item.get") : path === "/files/{key}" ? (method === "PUT" ? "file.put" : "file.get") : path === "/events" ? "event" : path.startsWith("/upstream/") ? "upstream" : "index";
      out.push({ service: n.id, method, path, uses: [...uses], kind, outbox: /session=session/.test(body) });
    }
    const by = (...t: string[]) => outs.filter((e) => t.includes(type(e.to))); const sql = outs.filter((e) => ["postgres", "mysql", "pgbouncer"].includes(type(e.to)));
    for (const e of by("mongodb")) { add("PUT", `/${e.to}/profiles/{user}`, [e], "mongo.put", "save a user's profile as one document"); add("GET", `/${e.to}/profiles/{user}`, [e], "mongo.get", "read a profile by its id"); }
    for (const e of by("elasticsearch")) { add("POST", `/${e.to}/documents`, [e], "search.index", "add a text to the index"); add("GET", `/${e.to}/find?q=`, [e], "search.find", "find texts, also with a typing mistake"); }
    for (const e of by("cassandra")) { add("POST", `/${e.to}/history/{user}`, [e], "cql.add", "append one event to a user's history"); add("GET", `/${e.to}/history/{user}`, [e], "cql.get", "read the latest events of one user"); }
    for (const e of by("qdrant")) { add("POST", `/${e.to}/points`, [e], "vector.add", "store a vector"); add("GET", `/${e.to}/similar?to=`, [e], "vector.find", "find the most similar ones"); }
    for (const e of by("postgres-replica")) add("GET", `/reports/${e.to}`, [e], "replica.list", "a report that reads from the replica");
    if (!sql.length) for (const e of by("redis")) add("POST", `/${e.to}/visits`, [e], "redis.incr", "count a visit");
    if (conf(n).auth && conf(n).auth !== "none") add("GET", "/me", [], "me", "a route with user: CurrentUser");
  }
  return out;
}

/** Everything reachable from outside, through a gateway if there is one. */
export function entriesOf(system: NormalizedSystem, routes: Route[]): Entry[] {
  const gates = system.nodes.filter((n) => n.type === "nginx"); const out: Entry[] = [];
  if (!gates.length) return routes.map((route) => ({ method: route.method, path: route.path, route }));
  for (const g of gates) for (const e of system.edges.filter((x) => x.from === g.id)) {
    const c = e.config as { path?: string; stripPrefix?: boolean }; const prefix = (c.path ?? "/").replace(/\/+$/, "");
    if (e.protocol === "http" && system.nodes.find((n) => n.id === e.to)?.type === "external-api") { out.push({ via: g.id, method: "GET", path: `${prefix}/`, route: { service: e.to, method: "GET", path: "/", uses: [], kind: "external" } }); continue; }
    for (const r of routes) { if (r.service !== e.to || (e.protocol === "ws") !== (r.kind === "ws")) continue;
      if (e.protocol === "ws") { out.push({ via: g.id, method: "WS", path: r.path.replace("/ws", prefix || ""), route: r }); continue; }
      const path = c.stripPrefix && prefix ? prefix + r.path : !prefix || r.path === prefix || r.path.startsWith(`${prefix}/`) ? r.path : undefined; if (path) out.push({ via: g.id, method: r.method, path, route: r }); }
  }
  // Two connections can claim one path: nginx sends it to the longest prefix.
  const seen = new Set<string>(); return out.filter((e) => { const k = `${e.via} ${e.method} ${e.path}`; if (seen.has(k)) return false; seen.add(k); return true; });
}
export type { NormalizedNode, NormalizedEdge, NormalizedSystem };
