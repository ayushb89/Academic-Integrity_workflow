import { useState } from "react";
import type { Span } from "../api/client";

const CLASS = (s: Span) =>
  s.kind === "EXCLUDED" ? "mark-excluded" : `${s.kind === "REWORDED" ? "mark-reworded" : "mark-copied"}${s.cited ? "" : " mark-uncited"}`;
const WHAT = (s: Span) =>
  s.kind === "EXCLUDED" ? "Quoted or in the reference list, so not counted"
    : s.kind === "REWORDED" ? `${s.method === "meaning" ? "Same meaning as" : "Reworded from"} a sentence in ${s.source}${s.similarity != null ? ` (${s.method === "meaning" ? "meaning match" : "similarity"} ${s.similarity})` : ""}`
    : `Copied word for word from ${s.source || "another document"} (${s.words} words)`;

/** The student's text as a marked paper: highlighter on evidence, numbered notes in the margin. */
export default function MarkedScript({ text, spans, legend = true }: { text: string; spans: Span[]; legend?: boolean }) {
  const [active, setActive] = useState<number | null>(null);
  const parts: React.ReactNode[] = [];
  let cursor = 0;
  const shown: { n: number; s: Span }[] = [];
  spans.forEach((s, i) => {
    const start = Math.max(s.start, cursor);
    if (start >= s.end) return;
    if (start > cursor) parts.push(text.slice(cursor, start));
    const n = shown.length + 1;
    shown.push({ n, s });
    parts.push(
      <mark key={i} id={`mark-${n}`} className={`${CLASS(s)} ${active === n ? "mark-active" : ""}`} onMouseEnter={() => setActive(n)} onMouseLeave={() => setActive(null)}>
        {text.slice(start, s.end)}<sup className="ml-0.5 font-sans text-[0.7rem] font-bold text-ink" aria-label={`note ${n}`}>{n}</sup>
      </mark>,
    );
    cursor = s.end;
  });
  parts.push(text.slice(cursor));

  if (!legend) return <div className="script" aria-label="Submitted text">{text}</div>;
  return (
    <div className="grid gap-8 lg:grid-cols-[minmax(0,1fr)_17rem]">
      <div className="reveal-marks script" aria-label="Submitted text with matched passages highlighted">{parts}</div>
      <aside aria-label="Notes on highlighted passages" className="text-sm">
        <ul className="mb-5 space-y-2 border-b border-rule pb-4">
          <li><span className="mark-copied px-1">Yellow</span> copied word for word</li>
          <li><span className="mark-reworded px-1">Blue</span> reworded from a source</li>
          <li><span className="mark-uncited">Red underline</span> no citation nearby</li>
          <li><span className="mark-excluded px-1">Grey</span> quoted or reference list, not counted</li>
        </ul>
        {shown.length === 0
          ? <p className="text-muted">Nothing in this text matched the comparison documents.</p>
          : <ol className="space-y-3">
              {shown.map(({ n, s }) => (
                <li key={n}>
                  <button type="button" onMouseEnter={() => setActive(n)} onMouseLeave={() => setActive(null)} onFocus={() => setActive(n)} onBlur={() => setActive(null)}
                          onClick={() => document.getElementById(`mark-${n}`)?.scrollIntoView({ behavior: "smooth", block: "center" })}
                          className={`w-full rounded-lg px-2 py-1.5 text-left hover:bg-desk ${active === n ? "bg-desk" : ""}`}>
                    <span className="mr-2 font-bold">{n}</span>{WHAT(s)}{s.kind !== "EXCLUDED" && !s.cited && <span className="block text-pen">No citation</span>}
                    {s.sourceSentence && <span className="mt-1 block font-serif italic text-muted">“{s.sourceSentence}”</span>}
                  </button>
                </li>
              ))}
            </ol>}
      </aside>
    </div>
  );
}
