/** Small pieces the sheets share, and what this studio adds to Covise's inspector. */
import { useEffect, useState, type ReactNode } from "react";
import { registry } from "@covise/blocks";
import { isMessaging, PROTOCOL_INFO, resolveConnection, suggestChannel, type NormalizedEdge, type NormalizedNode } from "@covise/core";
import { Icon, ProtocolGlyph, type IconName } from "@covise/webview/src/components/Icon";
import { edgeConfigFor } from "@covise/webview/src/canvas/Canvas";
import { useStore } from "@covise/webview/src/store";
import { relation, useUi } from "./host";
import { inside } from "./inside";
import type { Section } from "./world";
import { shell } from "./shell";

export function useBeat(ms = 400): number { const [n, set] = useState(0); useEffect(() => { const t = setInterval(() => set((x) => x + 1), ms); return () => clearInterval(t); }, [ms]); return n; }
export function Choice<T extends string | number>({ label, value, options, onChange }: { label: string; value: T; options: { id: T; label: string }[]; onChange: (v: T) => void }) {
  return <div className="choice" role="radiogroup" aria-label={label}>{options.map((o) => <button key={o.id} type="button" role="radio" aria-checked={o.id === value} onClick={() => onChange(o.id)}>{o.label}</button>)}</div>;
}
export function BlockGlyph({ type, size = 15 }: { type: string; size?: number }) { const m = registry.get(type); return <span className="tile-icon" data-category={m?.category}><Icon name={(m?.icon ?? "api") as IconName} size={size} /></span>; }
export function Sections({ list }: { list: Section[] }) {
  return <>{list.map((s, i) => <section key={s.title + i} className="inside">
    <h3>{s.title}</h3>{s.note && <p className="inside-note">{s.note}</p>}
    {s.kv && <dl className="inside-kv">{s.kv.map(([k, v]) => <div key={k}><dt>{k}</dt><dd>{v}</dd></div>)}</dl>}
    {s.slots?.map((x) => <div key={x.label} className="slots"><span>{x.label}</span><span className="slots-num">{x.used} of {x.size}{x.waiting ? `, ${x.waiting} waiting` : ""}</span><span className="slots-bar" data-full={(!x.good && x.used >= x.size) || undefined}><i style={{ width: `${Math.min(100, (x.used / Math.max(1, x.size)) * 100)}%` }} /></span></div>)}
    {s.rows && s.rows.length > 0 && <table><thead><tr>{s.cols!.map((c) => <th key={c} scope="col">{c}</th>)}</tr></thead><tbody>{s.rows.map((r) => <tr key={r.key} data-tone={r.tone}>{r.cells.map((c, j) => <td key={j}>{c}</td>)}</tr>)}</tbody></table>}
    {s.empty && !s.rows?.length && !s.slots?.length && <p className="inside-empty">{s.empty}</p>}
  </section>)}</>;
}
export function InsideView({ id }: { id: string }) { useBeat(); const s = useUi((u) => u.session); if (!s) return <p className="inside-empty">Run the system to look inside {id}.</p>; if (!s.world.blocks.has(id)) return <p className="inside-empty">{id} was added after the start. Restart to run it.</p>; return <Sections list={inside(s.world, id)} />; }

/** Every other block, and whether a connection from this one is possible. The same rule as dragging, with the reason written out. */
export function ConnectTo({ node }: { node: NormalizedNode }) {
  const system = useStore((s) => s.system); const [open, setOpen] = useState(false); const others = system.nodes.filter((n) => n.id !== node.id); if (!others.length) return null;
  const rows = others.map((n) => ({ n, r: relation(node.manifest, n.manifest) })).sort((a, b) => Number(b.r.ok) - Number(a.r.ok));
  return <section className="connect-to"><button type="button" className="button button-secondary" aria-expanded={open} onClick={() => setOpen(!open)}><Icon name="arrow" size={14} />Connect {node.id} to…</button>
    {open && <ul>{rows.map(({ n, r }) => <li key={n.id}><button type="button" disabled={!r.ok} onClick={() => { connect(node, n); setOpen(false); }}><BlockGlyph type={n.type} /><span><b>{n.id}</b><small>{r.text}</small></span>{r.ok && <ProtocolGlyph protocol={r.protocol as never} size={9} />}</button></li>)}</ul>}</section>;
}
function connect(a: NormalizedNode, b: NormalizedNode): void { const st = useStore.getState(); const r = resolveConnection(a.manifest, b.manifest); if (!r) return; const from = r.from === "source" ? a.id : b.id, to = r.from === "source" ? b.id : a.id; if (!isMessaging(r.protocol) && st.system.edges.some((e) => e.from === from && e.to === to && e.protocol === r.protocol)) { st.pushToast("info", `${from} is already connected to ${to}.`); return; } const index = st.model.edges.length; st.dispatch([{ op: "addEdge", from, to, config: edgeConfigFor(r.protocol, r.mode, isMessaging(r.protocol) ? suggestChannel(st.system, to, r.protocol, r.mode ?? "publish") : undefined) }], "Connect"); st.select({ kind: "edge", index }); }
export function BookLink({ page, children }: { page: string; children: ReactNode }) { return shell.inApp() ? <button type="button" className="link-button book-link" onClick={() => shell.handbook(page)}>{children}</button> : null; }
export function EdgeBook({ edge }: { edge: NormalizedEdge }) { const s = useStore((x) => x.system); const t = (id: string) => s.nodes.find((n) => n.id === id)?.type; return <BookLink page={`${t(edge.from)}>${t(edge.to)}`}>Read about this connection in the handbook</BookLink>; }
export { PROTOCOL_INFO };
