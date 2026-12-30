// Reads the designs the app wrote (build/yaml) with Covise's own parser, normaliser and rules, and compares the findings.
// Usage, from the Covise repository: npx tsx <this file> <build/yaml>
import { readFileSync, readdirSync } from "node:fs";
const root = process.cwd(); const dir = process.argv[2]!;
const core = await import(root + "/packages/core/src/index.ts"); const { registry } = await import(root + "/packages/blocks/src/index.ts");
const app = new Map(readFileSync(dir + "/app.tsv", "utf8").trim().split("\n").map((l) => { const [a, b] = l.split("\t"); return [a!, (b ?? "").split(",").filter(Boolean)] as const; }));
let bad = 0; const missing = new Map<string, number>();
for (const f of readdirSync(dir).filter((x) => x.endsWith(".yaml"))) {
  const p = core.parseSystem(readFileSync(dir + "/" + f, "utf8")); if (!p.ok) { bad++; console.log(f, "DOES NOT PARSE", p.error, p.line); continue; }
  const n = core.normalize(p.model, registry); const all = [...n.diagnostics, ...core.lint(n)]; const real = all.map((d: any) => d.severity + ":" + d.code).sort(); const mine = app.get(f.replace(".yaml", "")) ?? [];
  if (n.diagnostics.some((d: any) => d.severity === "error")) { bad++; console.log(f, n.diagnostics.map((d: any) => d.message)); }
  const only = mine.filter((x) => !real.includes(x)); if (only.length) { bad++; console.log(f, "only in the app:", only); }
  for (const x of new Set(real.filter((x) => !mine.includes(x)))) missing.set(x, (missing.get(x) ?? 0) + 1);
}
console.log(bad, "problems. Reported by Covise and not by the app:", Object.fromEntries(missing));
