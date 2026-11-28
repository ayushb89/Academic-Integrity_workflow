import type { ReactNode } from "react";
import { AlertTriangle, CheckCircle2, Info } from "lucide-react";

export function PageHeader({ title, intro, actions }: { title: string; intro?: ReactNode; actions?: ReactNode }) {
  return (
    <div className="mb-8 flex flex-wrap items-end justify-between gap-4">
      <div className="max-w-2xl">
        <div aria-hidden className="gold-rule mb-4" />
        <h1 className="text-[2rem] leading-[1.1] tracking-[-0.03em] md:text-[2.5rem]">{title}</h1>
        {intro && <p className="mt-3 text-[1.0625rem] text-muted">{intro}</p>}
      </div>
      {actions}
    </div>
  );
}

/** White panel. Used for things that are documents, forms or lists, not as decoration. */
export function Panel({ title, aside, children, className = "", pad = true }: { title?: string; aside?: ReactNode; children: ReactNode; className?: string; pad?: boolean }) {
  return (
    <section className={`card ${className}`}>
      {(title || aside) && (
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-rule px-6 py-4">
          {title && <h2 className="text-lg">{title}</h2>}
          {aside}
        </div>
      )}
      <div className={pad ? "p-5 md:p-6" : ""}>{children}</div>
    </section>
  );
}

/** Kept for older pages: a titled section without a frame. */
export function Section({ title, aside, children }: { title?: string; aside?: ReactNode; children: ReactNode }) {
  return (
    <section>
      {(title || aside) && <div className="mb-3 flex flex-wrap items-baseline justify-between gap-2">{title && <h2 className="text-lg font-semibold">{title}</h2>}{aside}</div>}
      {children}
    </section>
  );
}
export function Sheet({ children, className = "" }: { children: ReactNode; className?: string }) {
  return <div className={`card p-5 md:p-7 ${className}`}>{children}</div>;
}

const TONE: Record<string, string> = {
  LOW: "bg-[#E4F2EA] text-ok", CLEARED: "bg-[#E4F2EA] text-ok", NO_ACTION: "bg-[#E4F2EA] text-ok", OVERTURNED: "bg-[#E4F2EA] text-ok", RECORDED: "bg-[#E4F2EA] text-ok", CLOSED: "bg-[#ECECEE] text-ink",
  MEDIUM: "bg-[#FBEFD9] text-warn", WARNING: "bg-[#FBEFD9] text-warn", IN_REVIEW: "bg-[#FBEFD9] text-warn", APPEALED: "bg-[#FBEFD9] text-warn", UNVERIFIED: "bg-[#FBEFD9] text-warn",
  ANALYSING: "bg-[#E6F1FA] text-[#1F5480]", SUBMITTED: "bg-[#E6F1FA] text-[#1F5480]", ANALYSED: "bg-[#E6F1FA] text-[#1F5480]",
  HIGH: "bg-[#FBE5E3] text-pen", PENALTY: "bg-[#FBE5E3] text-pen", REJECTED: "bg-[#FBE5E3] text-pen",
};
const WORD: Record<string, string> = {
  LOW: "Low", MEDIUM: "Medium", HIGH: "High", UNVERIFIED: "Needs a person", CLEARED: "Cleared", NO_ACTION: "No action", WARNING: "Warning",
  PENALTY: "Penalty", OVERTURNED: "Overturned", SUBMITTED: "Submitted", ANALYSING: "Being checked", ANALYSED: "Checked", IN_REVIEW: "In review",
  RECORDED: "Decided", REJECTED: "Rejected", APPEALED: "Appealed", CLOSED: "Closed",
};
export function Badge({ value }: { value: string | null | undefined }) {
  if (!value) return <span className="text-sm text-muted">Not yet</span>;
  return <span className={`inline-flex items-center whitespace-nowrap dot rounded-full px-2.5 py-0.5 text-[0.8125rem] font-semibold ${TONE[value] ?? "bg-[#ECECEE] text-ink"}`}>{WORD[value] ?? value}</span>;
}

export function Alert({ kind = "error", children }: { kind?: "error" | "warn" | "ok" | "info"; children: ReactNode }) {
  const map = {
    error: ["border-[#F0C2BE] bg-[#FDF1F0] text-pen", AlertTriangle],
    warn: ["border-[#EBD3A8] bg-[#FDF6EA] text-ink", AlertTriangle],
    ok: ["border-[#BFDFCC] bg-[#EFF8F2] text-ink", CheckCircle2],
    info: ["border-rule bg-paper text-ink", Info],
  } as const;
  const [cls, Icon] = map[kind];
  return (
    <div role={kind === "error" ? "alert" : "status"} className={`flex gap-3 rounded-lg border px-4 py-3 text-sm ${cls}`}>
      <Icon aria-hidden className="mt-0.5 size-4 shrink-0" /><div>{children}</div>
    </div>
  );
}

export function Field({ label, children, hint }: { label: string; children: ReactNode; hint?: string }) {
  return (
    <label className="grid gap-1.5">
      <span className="text-sm font-semibold">{label}</span>
      {children}
      {hint && <span className="text-sm text-muted">{hint}</span>}
    </label>
  );
}

export const inputCls = "w-full rounded-xl border border-rule bg-paper px-3 py-2.5 text-base text-ink placeholder:text-muted/70 focus:border-brand focus:ring-4 focus:ring-brand/10";
export const btnPrimary = "press inline-flex items-center justify-center gap-2 rounded-full bg-brand px-5 py-2.5 font-semibold text-paper glow hover:bg-brand-deep disabled:cursor-not-allowed disabled:opacity-40";
export const btnSecondary = "press inline-flex items-center justify-center gap-2 rounded-full border border-rule bg-paper px-5 py-2.5 font-semibold text-ink shadow-[0_2px_10px_-4px_rgba(11,18,32,0.12)] hover:border-edge disabled:cursor-not-allowed disabled:opacity-40";
export const btnGhost = "press inline-flex items-center gap-2 rounded-lg px-3 py-2 font-semibold text-ink hover:bg-desk";

export function Empty({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="rounded-[14px] border border-dashed border-edge/70 bg-paper/70 px-6 py-12 text-center">
      <p className="text-lg font-semibold">{title}</p>
      {children && <div className="mt-1 text-sm text-muted">{children}</div>}
    </div>
  );
}

export function List({ items, empty }: { items: string[] | undefined; empty: string }) {
  if (!items || items.length === 0) return <p className="text-muted">{empty}</p>;
  return <ul className="list-disc space-y-1.5 pl-5">{items.map((i, k) => <li key={k}>{i}</li>)}</ul>;
}

/** Splits a phrase into words that fade and rise in one after another. */
export function Words({ text, base = 300, className = "" }: { text: string; base?: number; className?: string }) {
  const parts = text.split(" ");
  return (
    <span className={`words ${className}`} style={{ ["--base" as string]: `${base}ms` }} aria-label={text}>
      {parts.map((w, i) => <span key={i} aria-hidden style={{ ["--i" as string]: i }}>{w}{i < parts.length - 1 ? " " : ""}</span>)}
    </span>
  );
}

/** Coloured icon chip used in stat cards and lists. */
export function Chip({ children, tone = "brand" }: { children: ReactNode; tone?: "brand" | "ok" | "warn" | "pen" | "muted" }) {
  const c = { brand: "bg-brand-soft text-brand", ok: "bg-[#E8F6EE] text-ok", warn: "bg-[#FDF3E3] text-warn", pen: "bg-[#FDECEC] text-pen", muted: "bg-desk text-muted" }[tone];
  return <span className={`grid size-10 shrink-0 place-items-center rounded-xl ${c}`}>{children}</span>;
}
