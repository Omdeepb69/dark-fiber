/** What the app around the studio offers. In a plain browser the same calls fall back to the page's own storage. */
export interface Start { id: string; name: string; text?: string; title?: string; steps?: string[]; run?: boolean; send?: string; open?: string }
interface Native { get(key: string): string; put(key: string, value: string): void; share(name: string, text: string): void; paste(): string; copy(text: string): void; handbook(page: string): void; close(): void; start(): string; dark(): boolean }
declare global { interface Window { DarkFiber?: Native; __studioBack?: () => boolean; __studioOpen?: (s: string) => void } }
const n = () => window.DarkFiber;
export const shell = {
  get: (k: string): string => (n() ? n()!.get(k) : localStorage.getItem(k) ?? ""), put: (k: string, v: string): void => { if (n()) n()!.put(k, v); else localStorage.setItem(k, v); },
  share(name: string, text: string) { if (n()) n()!.share(name, text); else void navigator.clipboard?.writeText(text); }, copy(t: string) { if (n()) n()!.copy(t); else void navigator.clipboard?.writeText(t); }, paste: async () => (n() ? n()!.paste() : (await navigator.clipboard?.readText?.()) ?? ""),
  handbook(p: string) { if (n()) n()!.handbook(p); else console.log("handbook", p); }, close() { n()?.close(); }, inApp: () => !!n(),
  start(): Start | undefined { const s = n()?.start() ?? new URLSearchParams(location.search).get("start") ?? ""; return s ? (JSON.parse(s) as Start) : undefined; }, dark: () => n()?.dark() ?? new URLSearchParams(location.search).get("theme") !== "light",
};
