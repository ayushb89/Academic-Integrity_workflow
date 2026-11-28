import { Link } from "react-router-dom";
import { AlarmClock, ArrowUpRight, BellRing, Gavel, RefreshCcw, ServerCrash } from "lucide-react";
import { api, type Analytics, type IntegrityCase } from "../api/client";
import { usePolling } from "../api/usePolling";
import { Alert, Badge, PageHeader } from "../components/ui";

const COLORS: Record<string, string> = {
  LOW: "#16A34A", MEDIUM: "#F59E0B", HIGH: "#EF4444", UNVERIFIED: "#94A3B8", PENDING: "#CBD5E1",
  CLEARED: "#16A34A", NO_ACTION: "#4ADE80", WARNING: "#F59E0B", PENALTY: "#EF4444", OVERTURNED: "#3B5BFF", REJECTED: "#94A3B8", OPEN: "#CBD5E1",
};
const WORD: Record<string, string> = {
  LOW: "Low", MEDIUM: "Medium", HIGH: "High", UNVERIFIED: "Needs a person", PENDING: "Not scored yet", CLEARED: "Cleared",
  NO_ACTION: "No action", WARNING: "Warning", PENALTY: "Penalty", OVERTURNED: "Overturned", REJECTED: "Rejected", OPEN: "Still open",
};
const ORDER = ["HIGH", "MEDIUM", "LOW", "UNVERIFIED", "PENDING", "PENALTY", "WARNING", "NO_ACTION", "CLEARED", "OVERTURNED", "REJECTED", "OPEN"];
const sortKeys = (d: Record<string, number>) => Object.entries(d).filter(([, v]) => v > 0).sort((a, b) => ORDER.indexOf(a[0]) - ORDER.indexOf(b[0]));
const pct = (a: number, b: number) => (b ? Math.round((100 * a) / b) : 0);
const ago = (d: string) => { const m = Math.round((Date.now() - +new Date(d)) / 60000); return m < 1 ? "just now" : m < 60 ? `${m} min ago` : m < 1440 ? `${Math.round(m / 60)} h ago` : `${Math.round(m / 1440)} d ago`; };

/** Card shell used across this page: soft border, generous padding, title row. */
function Card({ title, note, children, className = "" }: { title?: string; note?: string; children: React.ReactNode; className?: string }) {
  return (
    <section className={`card p-6 ${className}`}>
      {title && <header className="mb-5 flex items-baseline justify-between gap-3"><h2 className="text-[1.0625rem] font-semibold tracking-tight">{title}</h2>{note && <span className="text-xs text-muted">{note}</span>}</header>}
      {children}
    </section>
  );
}

/** Smooth area chart for the last seven days. */
function Trend({ points }: { points: [string, number][] }) {
  const W = 560, H = 170, P = 18;
  const max = Math.max(1, ...points.map(([, v]) => v));
  const xy = points.map(([, v], i) => [P + (i * (W - 2 * P)) / Math.max(1, points.length - 1), H - 30 - (v / max) * (H - 60)] as const);
  const line = xy.reduce((d, [x, y], i, a) => {
    if (i === 0) return `M${x},${y}`;
    const [px, py] = a[i - 1]; const cx = (px + x) / 2;
    return `${d} C${cx},${py} ${cx},${y} ${x},${y}`;
  }, "");
  const area = `${line} L${xy[xy.length - 1][0]},${H - 30} L${xy[0][0]},${H - 30} Z`;
  return (
    <svg viewBox={`0 0 ${W} ${H}`} className="h-auto w-full" role="img" aria-label="Submissions per day for the last seven days">
      <defs><linearGradient id="trendFill" x1="0" x2="0" y1="0" y2="1"><stop offset="0" stopColor="#3B5BFF" stopOpacity="0.28" /><stop offset="1" stopColor="#3B5BFF" stopOpacity="0" /></linearGradient></defs>
      <line x1={P} x2={W - P} y1={H - 30} y2={H - 30} stroke="#E6E8EC" />
      <path d={area} fill="url(#trendFill)" />
      <path d={line} fill="none" stroke="#3B5BFF" strokeWidth="2.5" strokeLinecap="round" />
      {xy.map(([x, y], i) => (
        <g key={i}>
          <circle cx={x} cy={y} r={points[i][1] ? 4.5 : 3} fill="#fff" stroke="#3B5BFF" strokeWidth="2" />
          {points[i][1] > 0 && <text x={x} y={y - 12} textAnchor="middle" className="fill-ink text-[12px] font-semibold">{points[i][1]}</text>}
          <text x={x} y={H - 10} textAnchor="middle" className="fill-muted text-[11px]">{points[i][0]}</text>
        </g>
      ))}
    </svg>
  );
}

/** Ring gauge for a real percentage. */
function Ring({ value, color, label, sub }: { value: number; color: string; label: string; sub: string }) {
  const r = 30, c = 2 * Math.PI * r;
  return (
    <div className="card card-hover flex items-center gap-5 p-5">
      <svg viewBox="0 0 80 80" className="size-20 shrink-0 -rotate-90" aria-hidden>
        <circle cx="40" cy="40" r={r} fill="none" stroke="#EEF1F6" strokeWidth="8" />
        <circle cx="40" cy="40" r={r} fill="none" stroke={color} strokeWidth="8" strokeLinecap="round" strokeDasharray={`${(value / 100) * c} ${c}`} className="transition-[stroke-dasharray] duration-700" />
      </svg>
      <div>
        <p className="tnum text-[1.75rem] font-bold leading-none tracking-tight">{value}%</p>
        <p className="mt-1.5 font-semibold">{label}</p>
        <p className="text-sm text-muted">{sub}</p>
      </div>
    </div>
  );
}

/** Donut with the total in the middle and a legend beside it. */
function Donut({ data, center }: { data: Record<string, number>; center: string }) {
  const entries = sortKeys(data);
  const total = entries.reduce((a, [, v]) => a + v, 0);
  if (!total) return <p className="text-sm text-muted">No data yet.</p>;
  const r = 52, c = 2 * Math.PI * r;
  let off = 0;
  return (
    <div className="flex flex-wrap items-center gap-6">
      <div className="relative size-40 shrink-0">
        <svg viewBox="0 0 140 140" className="size-full -rotate-90" aria-hidden>
          <circle cx="70" cy="70" r={r} fill="none" stroke="#EEF1F6" strokeWidth="18" />
          {entries.map(([k, v]) => {
            const len = (v / total) * c; const seg = <circle key={k} cx="70" cy="70" r={r} fill="none" stroke={COLORS[k] ?? "#3B5BFF"} strokeWidth="18" strokeDasharray={`${Math.max(0, len - 2)} ${c}`} strokeDashoffset={-off} />;
            off += len; return seg;
          })}
        </svg>
        <div className="absolute inset-0 grid place-items-center text-center"><div><p className="tnum text-3xl font-bold leading-none">{total}</p><p className="mt-1 text-xs text-muted">{center}</p></div></div>
      </div>
      <ul className="grid min-w-[12rem] flex-1 gap-2">
        {entries.map(([k, v]) => (
          <li key={k} className="flex items-center gap-3 rounded-xl px-3 py-2 transition-colors duration-150 hover:bg-desk">
            <span className="size-2.5 shrink-0 rounded-full" style={{ background: COLORS[k] ?? "#3B5BFF" }} />
            <span className="flex-1 text-sm">{WORD[k] ?? k}</span>
            <b className="tnum">{v}</b>
            <span className="tnum w-10 text-right text-xs text-muted">{pct(v, total)}%</span>
          </li>
        ))}
      </ul>
    </div>
  );
}

/** Tapered funnel: each stage narrower than the one before it. */
function Funnel({ steps }: { steps: [string, number, string][] }) {
  const top = Math.max(1, steps[0][1]);
  return (
    <ol className="grid gap-2">
      {steps.map(([label, v, sub], i) => (
        <li key={label} className="grid grid-cols-[7.5rem_1fr_4.5rem] items-center gap-4">
          <span><span className="block text-sm font-semibold">{label}</span><span className="text-xs text-muted">{sub}</span></span>
          <span className="relative h-10">
            <span className="absolute inset-y-0 left-1/2 flex -translate-x-1/2 items-center justify-center rounded-xl text-sm font-bold text-paper transition-[width] duration-700"
              style={{ width: `${Math.max(10, (v / top) * 100)}%`, background: `rgba(59,91,255,${1 - i * 0.15})` }}>{v}</span>
          </span>
          <span className="tnum text-right text-sm text-muted">{i === 0 ? "100%" : `${pct(v, steps[i - 1][1])}%`}</span>
        </li>
      ))}
    </ol>
  );
}

/** Histogram of copied-word scores with the DMN thresholds drawn on it. */
function Histogram({ cases }: { cases: IntegrityCase[] }) {
  const bins = [0, 0, 0, 0, 0, 0];
  const labels = ["0–4", "5–7", "8–14", "15–19", "20–39", "40+"];
  cases.forEach(c => { const v = c.similarityScore; if (v == null) return; bins[v < 5 ? 0 : v < 8 ? 1 : v < 15 ? 2 : v < 20 ? 3 : v < 40 ? 4 : 5]++; });
  const max = Math.max(1, ...bins);
  const tone = (i: number) => (i < 2 ? "#16A34A" : i < 4 ? "#F59E0B" : "#EF4444");
  return (
    <div>
      <div className="relative flex h-48 items-end gap-2 border-b border-rule pb-0">
        {bins.map((b, i) => (
          <div key={i} className="group flex h-full flex-1 flex-col items-center justify-end gap-1.5">
            <span className="tnum text-xs font-semibold text-muted group-hover:text-ink">{b}</span>
            <div className="w-full rounded-t-lg transition-[height,opacity] duration-700 group-hover:opacity-90" style={{ height: `${(b / max) * 80}%`, minHeight: b ? 6 : 2, background: tone(i), opacity: 0.85 }} />
          </div>
        ))}
        <span className="pointer-events-none absolute inset-y-0 left-1/3 border-l-2 border-dashed border-warn/60"><span className="absolute -top-1 left-1.5 whitespace-nowrap rounded bg-paper px-1 text-[11px] font-semibold text-warn">Review from 8%</span></span>
        <span className="pointer-events-none absolute inset-y-0 left-2/3 border-l-2 border-dashed border-pen/60"><span className="absolute -top-1 left-1.5 whitespace-nowrap rounded bg-paper px-1 text-[11px] font-semibold text-pen">High from 20%</span></span>
      </div>
      <div className="mt-2 flex gap-2">{labels.map(l => <span key={l} className="flex-1 text-center text-xs text-muted">{l}%</span>)}</div>
    </div>
  );
}

function Hero({ data, cases }: { data: Analytics; cases: IntegrityCase[] }) {
  const mins = data.avgSecondsToDecision != null ? data.avgSecondsToDecision / 60 : null;
  const time = mins == null ? "–" : mins < 1 ? `${Math.round(mins * 60)} s` : mins < 60 ? `${mins.toFixed(1)} min` : `${(mins / 60).toFixed(1)} h`;
  const open = cases.filter(c => !c.finalOutcome && c.status !== "REJECTED").length;
  const days = Object.entries(data.submissionsPerDay).map(([d, v]) => [new Date(d).toLocaleDateString(undefined, { weekday: "short" }), v] as [string, number]);
  const week = days.reduce((a, [, v]) => a + v, 0);
  return (
    <section className="card relative overflow-hidden p-0">
      <div aria-hidden className="pointer-events-none absolute -right-24 -top-24 size-72 rounded-full bg-brand/10 blur-3xl" />
      <div className="relative grid gap-6 p-6 md:p-8 lg:grid-cols-[1fr_1.35fr]">
        <div className="flex flex-col justify-between gap-6">
          <div>
            <p className="text-sm font-semibold text-brand">This term</p>
            <p className="tnum mt-2 text-[3.5rem] font-bold leading-none tracking-[-0.04em]">{data.total}<span className="ml-2 align-middle text-lg font-semibold tracking-normal text-muted">submissions</span></p>
            <p className="mt-4 max-w-sm text-[0.9375rem] text-muted"><b className="text-ink">{data.decided}</b> decided and <b className="text-ink">{open}</b> still with a reviewer. A decided case takes <b className="text-ink">{time}</b> on average from upload to outcome.</p>
          </div>
          <dl className="grid grid-cols-3 gap-3">
            {([["This week", week], ["Open", open], ["Avg. decision", time]] as const).map(([l, v]) => (
              <div key={l} className="rounded-2xl bg-desk px-4 py-3"><dt className="text-xs text-muted">{l}</dt><dd className="tnum mt-0.5 text-lg font-bold">{v}</dd></div>
            ))}
          </dl>
        </div>
        <div className="rounded-2xl border border-rule bg-paper/70 p-4 backdrop-blur">
          <p className="mb-1 flex items-center justify-between text-sm font-semibold">Submissions, last 7 days<span className="text-xs font-normal text-muted">per day</span></p>
          <Trend points={days} />
        </div>
      </div>
    </section>
  );
}

export default function AnalyticsPage() {
  const { data, error } = usePolling(api.analytics, 10000);
  const cases = usePolling(api.cases, 10000).data ?? [];
  const checked = cases.filter(c => c.status !== "REJECTED");
  const flagged = cases.filter(c => c.riskLevel === "MEDIUM" || c.riskLevel === "HIGH");
  const decided = cases.filter(c => c.finalOutcome);
  const upheld = cases.filter(c => c.finalOutcome === "WARNING" || c.finalOutcome === "PENALTY");
  const autoCleared = cases.filter(c => c.reviewRoute === "AUTO_CLEAR").length;
  const watch = Object.values(cases.reduce<Record<string, { name: string; id: string; n: number; max: number; high: number }>>((acc, c) => {
    acc[c.studentId] ??= { name: c.studentName, id: c.studentId, n: 0, max: 0, high: 0 };
    const s = acc[c.studentId]; s.n++; s.max = Math.max(s.max, c.similarityScore ?? 0); if (c.riskLevel === "HIGH") s.high++; return acc;
  }, {})).sort((a, b) => b.high - a.high || b.max - a.max).slice(0, 5);
  const recent = [...cases].sort((a, b) => +new Date(b.updatedAt) - +new Date(a.updatedAt)).slice(0, 6);
  const flagN = data ? data.flaggedConfirmed + data.flaggedCleared : 0;

  return (
    <div>
      <PageHeader title="Analytics" intro="How cases move through the review process, from upload to decision."
        actions={<span className="inline-flex items-center gap-2 rounded-full border border-rule bg-paper px-3.5 py-1.5 text-sm font-medium text-muted shadow-sm"><span className="relative flex size-2"><span className="absolute inline-flex size-full animate-ping rounded-full bg-ok opacity-60" /><span className="relative inline-flex size-2 rounded-full bg-ok" /></span>Live, refreshes every 10 s</span>} />
      {error && <Alert>{error}</Alert>}
      {data && (
        <div className="grid gap-6">
          <Hero data={data} cases={cases} />

          <div className="grid gap-4 md:grid-cols-3">
            <Ring value={pct(data.decided, data.total)} color="#3B5BFF" label="Decided" sub={`${data.decided} of ${data.total} cases have an outcome`} />
            <Ring value={pct(data.flaggedConfirmed, flagN)} color="#EF4444" label="Flags upheld" sub="Medium and High cases ending in a warning or penalty" />
            <Ring value={pct(autoCleared, checked.length)} color="#16A34A" label="Cleared automatically" sub="Low risk, no reviewer time needed" />
          </div>

          <div className="grid gap-6 lg:grid-cols-2">
            <Card title="Review priority" note="from the DMN risk table"><Donut data={data.byRisk} center="cases" /></Card>
            <Card title="Outcomes" note="recorded decisions"><Donut data={data.byOutcome} center="cases" /></Card>
          </div>

          <div className="grid gap-6 lg:grid-cols-[1.1fr_1fr]">
            <Card title="Review funnel" note="share kept at each step">
              <Funnel steps={[["Submitted", cases.length, "every upload"], ["Checked", checked.length, "readable text"], ["Flagged", flagged.length, "Medium or High"], ["Decided", decided.length, "outcome recorded"], ["Upheld", upheld.length, "warning or penalty"]]} />
            </Card>
            <Card title="How much was copied" note="share of words matching a source"><Histogram cases={checked} /></Card>
          </div>

          <div className="grid gap-6 lg:grid-cols-2">
            <Card title="Students to watch" note="most High cases first">
              {watch.length === 0 ? <p className="text-sm text-muted">No data yet.</p> : (
                <ul className="grid gap-1">{watch.map(s => (
                  <li key={s.id} className="flex items-center gap-3 rounded-xl px-2 py-2.5 transition-colors hover:bg-desk">
                    <span aria-hidden className="grid size-9 shrink-0 place-items-center rounded-full bg-brand-soft text-xs font-bold text-brand">{s.name.split(/\s+/).map(w => w[0]).slice(0, 2).join("")}</span>
                    <span className="min-w-0 flex-1"><span className="block truncate font-semibold">{s.name}</span><span className="text-xs text-muted">{s.id}, {s.n} submission{s.n === 1 ? "" : "s"}</span></span>
                    {s.high > 0 && <span className="rounded-full bg-[#FDECEC] px-2.5 py-0.5 text-xs font-semibold text-pen">{s.high} High</span>}
                    <span className="w-24"><span className="block h-1.5 rounded-full bg-desk"><span className="block h-full rounded-full" style={{ width: `${Math.min(100, s.max)}%`, background: s.max >= 20 ? "#EF4444" : s.max >= 8 ? "#F59E0B" : "#16A34A" }} /></span><span className="tnum mt-1 block text-right text-xs text-muted">max {s.max}% copied</span></span>
                  </li>
                ))}</ul>
              )}
            </Card>
            <Card title="Recent activity">
              <ol className="relative grid gap-0.5 before:absolute before:bottom-3 before:left-[0.6rem] before:top-3 before:w-px before:bg-rule">
                {recent.map(c => (
                  <li key={c.id}>
                    <Link to={`/app/cases/${c.id}`} className="group relative flex items-center gap-3 rounded-xl py-2 pl-7 pr-2 transition-colors hover:bg-desk">
                      <span aria-hidden className="absolute left-1.5 size-2.5 rounded-full ring-4 ring-paper" style={{ background: COLORS[c.riskLevel ?? "PENDING"] ?? "#CBD5E1" }} />
                      <span className="min-w-0 flex-1"><span className="block truncate text-sm font-semibold group-hover:text-brand">{c.fileName}</span><span className="text-xs text-muted">{c.studentName}, {ago(c.updatedAt)}</span></span>
                      <Badge value={c.finalOutcome ?? c.status} />
                      <ArrowUpRight aria-hidden className="size-4 text-muted opacity-0 transition-opacity group-hover:opacity-100" />
                    </Link>
                  </li>
                ))}
              </ol>
            </Card>
          </div>

          <Card title="Workflow events" note="timers, errors and re-checks fired by the BPMN model">
            <div className="grid grid-cols-2 gap-3 md:grid-cols-5">
              {([[BellRing, "Faculty reminders", data.notifications.FACULTY_REMINDER ?? 0, "non-interrupting timer"], [Gavel, "Auto-escalated", data.autoEscalations, "faculty did not review in time"],
                [AlarmClock, "Dean alerts", data.notifications.DEAN_ESCALATION ?? 0, "board decision late"], [ServerCrash, "Checked by hand", data.analysisOutages, "analysis service down"],
                [RefreshCcw, "Earlier cases re-checked", data.peerRechecks, "peer copy found later"]] as const).map(([I, l, v, d]) => (
                <div key={l} className="group rounded-2xl border border-rule p-4 transition-colors duration-200 hover:border-brand/40 hover:bg-brand-soft/40">
                  <span className="grid size-9 place-items-center rounded-xl bg-brand-soft text-brand transition-colors group-hover:bg-brand group-hover:text-paper"><I className="size-4" aria-hidden /></span>
                  <p className="tnum mt-3 text-2xl font-bold">{v}</p>
                  <p className="text-sm font-medium">{l}</p>
                  <p className="text-xs text-muted">{d}</p>
                </div>
              ))}
            </div>
          </Card>
        </div>
      )}
    </div>
  );
}
