// Writes assets/content/covise.tsv from Covise's own source, so the app never describes a block or setting that does not exist.
// Usage, from the Covise repository: npx tsx <this file> <output>
import { writeFileSync } from "node:fs";
import { execSync } from "node:child_process";
const root = process.cwd();
const { z } = await import(root + "/node_modules/zod/index.js");
const { MANIFESTS } = await import(root + "/packages/blocks/src/index.ts");
const { EDGE_CONFIG, PROTOCOL_INFO } = await import(root + "/packages/core/src/index.ts");
const out: string[] = [];
const row = (...c: unknown[]) => out.push(c.map((x) => String(x ?? "").replace(/[\t\n]+/g, " ")).join("\t"));
const cfg = (s: any) => { for (const [k, v] of Object.entries<any>(z.toJSONSchema(s, { io: "input" }).properties ?? {})) row("cfg", k, v.enum ? "enum" : v.type, v.default, v.minimum, v.maximum, v.enum?.join(","), v.title, v.description, v.group); };
row("version", JSON.parse(execSync("cat packages/extension/package.json", { encoding: "utf8" })).version, execSync("git rev-parse --short HEAD", { encoding: "utf8" }).trim());
for (const m of MANIFESTS as any[]) {
  row("block", m.type, m.label, m.category, m.technology, m.serves.join(","), m.calls.join(","), m.defaultId, !!m.entrypoint, m.description);
  cfg(m.config);
  row("learn", m.learn.summary); m.learn.useWhen.forEach((x: string) => row("use", x)); m.learn.avoidWhen.forEach((x: string) => row("avoid", x)); m.learn.pitfalls.forEach((x: string) => row("pitfall", x)); row("scaling", m.learn.scaling);
}
for (const [p, i] of Object.entries<any>(PROTOCOL_INFO)) { row("proto", p, i.label, i.style, i.description); cfg((EDGE_CONFIG as any)[p]); }
writeFileSync(process.argv[2], out.join("\n") + "\n"); console.log(out.length, "rows");
