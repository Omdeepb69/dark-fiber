/** A small discrete-event engine. A process is a generator that yields what it waits for. */
export type Wait = (resume: (v?: unknown) => void, fail: (e: unknown) => void) => void;
export type Proc<T = void> = Generator<Wait, T, any>;

export class Sim {
  private heap: { t: number; n: number; f: () => void }[] = [];
  private n = 0;
  constructor(public now: number) {}
  at(t: number, f: () => void): void {
    const h = this.heap; const e = { t: Math.max(t, this.now), n: this.n++, f }; let i = h.push(e) - 1;
    while (i > 0) { const p = (i - 1) >> 1; if (before(h[p]!, e)) break; h[i] = h[p]!; i = p; }
    h[i] = e;
  }
  /** Runs everything due up to t. Stops early after `budget` events, so a page stays responsive; true when done. */
  run(t: number, budget = Infinity): boolean {
    const h = this.heap;
    while (h.length && h[0]!.t <= t) {
      if (budget-- <= 0) return false;
      const top = h[0]!; const last = h.pop()!;
      if (h.length) { let i = 0; for (;;) { let c = 2 * i + 1; if (c >= h.length) break; if (c + 1 < h.length && before(h[c + 1]!, h[c]!)) c++; if (before(last, h[c]!)) break; h[i] = h[c]!; i = c; } h[i] = last; }
      this.now = top.t; top.f();
    }
    this.now = Math.max(this.now, t);
    return true;
  }
  spawn<T>(p: Proc<T>, done: (v: T) => void = () => {}, fail: (e: unknown) => void = () => {}): void {
    const step = (kind: "next" | "throw", v: unknown): void => {
      let r: IteratorResult<Wait, T>;
      try { r = kind === "next" ? p.next(v) : p.throw(v); } catch (e) { fail(e); return; }
      if (r.done) { done(r.value); return; }
      let used = false;
      r.value((x) => { if (!used) { used = true; step("next", x); } }, (e) => { if (!used) { used = true; step("throw", e); } });
    };
    step("next", undefined);
  }
  *wait(ms: number): Proc { yield (resume) => this.at(this.now + ms, () => resume()); }
  /** Runs p, or throws `late()` after ms. The work itself goes on, as it does in a real server whose client gave up. */
  *within<T>(ms: number, p: Proc<T>, late: () => Error): Proc<T> {
    return (yield (resume, fail) => { this.spawn(p, resume as (v: T) => void, fail); this.at(this.now + ms, () => fail(late())); }) as T;
  }
}
const before = (a: { t: number; n: number }, b: { t: number; n: number }) => a.t < b.t || (a.t === b.t && a.n < b.n);

/** So many at once; the rest wait in line. Used for CPU cores, connection pools and prefetch. */
export class Slots {
  used = 0; waiting: { go: () => void; no: (e: unknown) => void; gone: boolean }[] = []; busy = 0; private last: number;
  constructor(private sim: Sim, public size: number) { this.last = sim.now; }
  private mark() { this.busy += Math.min(this.used, this.size) * (this.sim.now - this.last); this.last = this.sim.now; }
  /** Slot-milliseconds used so far. */
  total() { this.mark(); return this.busy; }
  get queue() { return this.waiting.filter((w) => !w.gone).length; }
  *take(timeout = Infinity, late?: () => Error): Proc {
    if (this.used < this.size) { this.mark(); this.used++; return; }
    yield (resume, fail) => { const w = { go: () => resume(), no: fail, gone: false }; this.waiting.push(w); if (timeout < Infinity) this.sim.at(this.sim.now + timeout, () => { if (!w.gone && this.waiting.includes(w)) { w.gone = true; this.waiting = this.waiting.filter((x) => x !== w); fail(late?.() ?? new Error("timeout")); } }); };
  }
  /** Whoever stands in line is told that it will not happen. */
  abort(e: unknown): void { for (const w of this.waiting.splice(0)) if (!w.gone) { w.gone = true; this.sim.at(this.sim.now, () => w.no(e)); } }
  free(): void { this.mark(); const w = this.waiting.shift(); if (w) { w.gone = true; this.sim.at(this.sim.now, w.go); } else this.used--; }
}

export function random(seed: number): () => number { let a = seed >>> 0; return () => { a = (a + 0x6d2b79f5) | 0; let t = Math.imul(a ^ (a >>> 15), 1 | a); t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t; return ((t ^ (t >>> 14)) >>> 0) / 4294967296; }; }
