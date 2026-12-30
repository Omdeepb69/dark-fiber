/** Plays the part of VS Code for Covise's canvas: it holds the document, applies edits, generates, runs, and answers questions about the run. */
import { registry } from "@covise/blocks";
import { applyOps, parseSystem, resolveConnection, type BlockManifest, type HostMessage, type NormalizedSystem, type Op, type Position, type WebviewMessage } from "@covise/core";
import { locateCode } from "@covise/codegen/src/locate";
import type { GeneratedFile } from "@covise/codegen/src/types";
import { autoLayout } from "@covise/webview/src/canvas/layout";
import { useStore } from "@covise/webview/src/store";
import { create } from "zustand";
import { filesOf } from "./routes";
import { Session, systemOf, type Step2 } from "./session";
import { shell, type Start } from "./shell";

export type Sheet = "blocks" | "send" | "traffic" | "break" | "measure" | "design" | "code" | "text" | "task" | null;
export interface Story { id: string; steps: Step2[]; at: number; playing: boolean; title: string }
interface Ui { sheet: Sheet; down: boolean; design: { id: string; name: string }; designs: { id: string; name: string }[]; task?: Task; session?: Session; stale: boolean; rate: number; story?: Story; file?: { path: string; line?: number; note?: string }; canUndo: boolean; answer?: { req: string; status: number; body: string; ms: number; trace: string }; beat: number }
export interface Task { kind: "demo" | "challenge" | "interview"; id: string; title: string; steps?: string[]; send?: string }
export const useUi = create<Ui>(() => ({ sheet: null, down: true, design: { id: "mine", name: "My design" }, designs: [], stale: false, rate: 4, canUndo: false, beat: 0 }));
const set = useUi.setState; const ui = useUi.getState;
const EMPTY = "version: 1\nname: my-design\n";
let text = EMPTY; let undo: string[] = []; let version = 1; const listeners = new Set<(m: HostMessage) => void>();
const send = (m: HostMessage) => listeners.forEach((l) => l(m)); const later = (m: HostMessage) => setTimeout(() => send(m), 0);
export const currentText = () => text;

// On a tall screen the diagram runs downward: what the file calls right is down, and its rows become columns. The file never notices.
let KX = 1.8; const KY = 0.5;
const turn = (p: Position): Position => ({ x: p.y * KX, y: p.x * KY }); const back = (p: Position): Position => ({ x: Math.round(p.y / KY), y: Math.round(p.x / KX) });
function places(sys: NormalizedSystem, model: { layout: Record<string, Position> }): Record<string, Position> { const auto = sys.nodes.some((n) => !model.layout[n.id]) ? autoLayout(sys) : {}; return Object.fromEntries(sys.nodes.map((n) => [n.id, model.layout[n.id] ?? auto[n.id] ?? { x: 0, y: 0 }])); }
/** Columns as close as they can be without two blocks touching. Worked out when a design opens, then kept, so that nothing jumps while it is edited. */
function squeeze(): void { const p = parseSystem(text); const s = p.ok ? systemOf(text) : undefined; if (!p.ok || !s) return; const at = Object.values(places(s, p.model)); let k = 1; for (const a of at) for (const b of at) { const dy = Math.abs(a.y - b.y); if (dy > 20 && Math.abs(a.x - b.x) * KY < 96) k = Math.max(k, 212 / dy); } KX = Math.min(2.4, k); }
function shown(): string { const p = parseSystem(text); const s = p.ok ? systemOf(text) : undefined; if (!p.ok || !s?.nodes.length) return text; const at = places(s, p.model); return applyOps(text, [{ op: "moveNodes", positions: ui().down ? Object.fromEntries(Object.entries(at).map(([k, v]) => [k, turn(v)])) : at }]); }
export function show(): void { send({ type: "document", text: shown(), version: ++version }); }
export function setDown(down: boolean): void { (globalThis as any).__down = down; if (ui().down === down) return; set({ down }); squeeze(); show(); }

const list = (): { id: string; name: string }[] => { try { return JSON.parse(shell.get("designs") || "[]"); } catch { return []; } };
function save(): void { const d = ui().design; shell.put(`design:${d.id}`, text); if (!d.id.includes(":") && !ui().designs.some((x) => x.id === d.id)) { const designs = [...ui().designs, d]; shell.put("designs", JSON.stringify(designs)); set({ designs }); } }
export function rename(name: string): void { const design = { ...ui().design, name }; const designs = ui().designs.map((d) => (d.id === design.id ? design : d)); shell.put("designs", JSON.stringify(designs)); set({ design, designs }); }
export function change(next: string): void { undo.push(text); if (undo.length > 60) undo.shift(); text = next; set({ canUndo: true, stale: !!ui().session && systemsDiffer() }); save(); show(); }
export function undoLast(): void { const t = undo.pop(); if (t === undefined) return; text = t; set({ canUndo: undo.length > 0, stale: !!ui().session && systemsDiffer() }); save(); show(); }
const bare = (t: string) => { const p = parseSystem(t); return p.ok ? JSON.stringify({ n: Object.entries(p.model.nodes).map(([k, v]) => [k, v.type, v.config]), e: p.model.edges }) : t; };
const systemsDiffer = () => bare(text) !== bare(ui().session!.text);
export function load(design: { id: string; name: string }, fallback: string, task?: Task, fresh = false): void { stop(); text = (!fresh && shell.get(`design:${design.id}`)) || fallback; undo = []; useStore.getState().select(null); set({ design, task, canUndo: false, sheet: task ? "task" : null, story: undefined, answer: undefined, file: undefined }); shell.put("last", JSON.stringify(design)); squeeze(); show(); setTimeout(() => window.dispatchEvent(new Event("studio:fit")), 60); }
export const newDesign = (): void => { const id = `d${Date.now()}`; const n = ui().designs.length + 1; load({ id, name: `Design ${n}` }, `version: 1\nname: design-${n}\n`); set({ sheet: "blocks" }); };
export function removeDesign(id: string): void { const designs = ui().designs.filter((d) => d.id !== id); shell.put("designs", JSON.stringify(designs)); shell.put(`design:${id}`, ""); set({ designs }); if (ui().design.id === id) load({ id: "mine", name: "My design" }, EMPTY); }
export function open(s: Start | undefined): void { set({ designs: list() }); if (!s) { let last = { id: "mine", name: "My design" }; try { last = JSON.parse(shell.get("last")) ?? last; } catch { /* first start */ } if (last.id.includes(":")) last = { id: "mine", name: "My design" }; load(last, EMPTY); return; } load({ id: s.id, name: s.name }, s.text ?? EMPTY, s.steps ? { kind: "demo", id: s.id, title: s.title ?? s.name, steps: s.steps, send: s.send } : undefined, !!s.text && s.id.startsWith("demo:")); if (s.open) set({ sheet: s.open as Sheet }); if (s.run) setTimeout(() => run(), 500); }

/** Starts the simulated system. Returns it, or undefined when the design has an error. */
export function run(): Session | undefined {
  stop(); const s = systemOf(text); const f = filesOf(text); const toast = useStore.getState().pushToast; if (!s || !s.nodes.length) { toast("info", "There is nothing to run yet. Add some blocks first."); set({ sheet: "blocks" }); return; }
  if (!f.ok) { toast("error", f.errors[0]!); useStore.getState().select(null); set({ sheet: "design" }); return; }
  const x = new Session(text, s, (m) => send(m)); set({ session: x, stale: false, story: undefined, answer: undefined }); send({ type: "runState", state: "running" }); x.start(ui().rate); return x;
}
export function stop(): void { const s = ui().session; if (!s) return; s.stop(); set({ session: undefined, stale: false, story: undefined }); send({ type: "runState", state: "stopped" }); }
export function setRate(rate: number): void { set({ rate }); if (ui().session) ui().session!.rate = rate; }
export function follow(id: string, title: string): void { const s = ui().session; if (!s) return; const steps = s.story(id); if (!steps.length) { useStore.getState().pushToast("info", "This request is no longer in memory."); return; } useStore.getState().select(null); set({ story: { id, title, steps, at: 0, playing: true }, sheet: null }); }

export function files(): GeneratedFile[] { return filesOf(text).files; }
function openCode(target: { kind: "node"; id: string } | { kind: "edge"; index: number }): void { const s = systemOf(text); const all = files(); if (!s) return; const at = locateCode(s, target, (p) => all.find((f) => f.path === p)?.content, (d) => [...new Set(all.filter((f) => f.path.startsWith(d.replace(/\/$/, "") + "/")).map((f) => f.path.slice(d.replace(/\/$/, "").length + 1).split("/")[0]!))]); if (at) set({ file: at, sheet: "code" }); else useStore.getState().pushToast("info", "Nothing is generated for this one: it is not run by Covise."); }

window.__coviseBridge = {
  post(m: WebviewMessage) {
    switch (m.type) {
      case "ready": setTimeout(show, 0); /* what is open by then, not what is open now */ later({ type: "runState", state: "stopped" }); break;
      case "ops": try { const ops: Op[] = []; const p = parseSystem(text); const s = systemOf(text); const many = m.ops.filter((o) => o.op === "addNode").length > 1; if (p.ok && s?.nodes.some((n) => !p.model.layout[n.id])) ops.push({ op: "moveNodes", positions: places(s, p.model) });
          for (const o of m.ops) ops.push(!ui().down || many ? o : o.op === "addNode" ? { ...o, position: back(o.position) } : o.op === "moveNodes" ? { ...o, positions: Object.fromEntries(Object.entries(o.positions).map(([k, v]) => [k, back(v)])) } : o); change(applyOps(text, ops)); if (many) { squeeze(); show(); } if (many) setTimeout(() => window.dispatchEvent(new Event("studio:fit")), 60); } catch (x) { later({ type: "error", message: (x as Error).message }); } break;
      case "generate": set({ sheet: "code", file: undefined }); later({ type: "generated", summary: { at: Date.now(), ok: true, written: files().length, created: 0, removed: 0, conflicts: [] } }); break;
      case "run": run(); break; case "stop": stop(); break; case "openText": set({ sheet: "text" }); break; case "openCode": openCode(m.target); break;
      case "getTrace": ui().session?.trace(m.traceId); break; case "liveAt": if (ui().session) { ui().session!.viewAt = m.at; ui().session!.publish(); } break;
    }
  },
  subscribe(l) { listeners.add(l); return () => listeners.delete(l); },
};

/** Why two blocks can or cannot be joined, in words. */
export function relation(a: BlockManifest, b: BlockManifest): { ok: boolean; text: string; protocol?: string; mode?: string; flip?: boolean } {
  const r = resolveConnection(a, b); if (r) return { ok: true, protocol: r.protocol, mode: r.mode, flip: r.from === "target", text: r.mode === "consume" ? `${r.from === "target" ? b.label : a.label} consumes from ${r.from === "target" ? a.label : b.label}` : r.mode === "publish" ? `${a.label} publishes to ${b.label}` : `${a.label} calls ${b.label}` };
  if (resolveConnection(b, a)) return { ok: false, text: `The other way round: ${b.label} calls ${a.label}. Start from ${b.label}.` };
  if (a.type === "nginx" && b.category === "external") return { ok: false, text: "The gateway passes visitors on to your own services. Calls to somebody else's API start in a service." };
  if (b.type === "nginx") return { ok: false, text: "The gateway is where the outside world comes in. Nothing inside the system calls it." };
  if (!a.calls.length && !b.calls.length) return { ok: false, text: `Both only answer. Neither ${a.label} nor ${b.label} ever starts a call, so a service has to stand between them.` };
  if (!a.calls.length) return { ok: false, text: `${a.label} only answers, and ${b.label} has no way to talk to it.` };
  if (!b.serves.length) return { ok: false, text: `Nothing can call ${b.label}: it does not listen for requests. It fetches its own work from a broker.` };
  return { ok: false, text: `${a.label} cannot speak ${b.label}'s protocol. Put a service between them.` };
}
export { registry };
