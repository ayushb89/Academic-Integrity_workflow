import { api } from "../api/client";
import { usePolling } from "../api/usePolling";
import { Link } from "react-router-dom";
import { Alert, Badge, Chip, PageHeader, Panel } from "../components/ui";
import { AlarmClock, BellRing, CheckCheck, FileStack, Gavel, RefreshCcw, ServerCrash, Timer, Users } from "lucide-react";

const COLORS: Record<string, string> = { LOW: "#16A34A", MEDIUM: "#F59E0B", HIGH: "#EF4444", UNVERIFIED: "#94A3B8", PENDING: "#CBD5E1",
  CLEARED: "#16A34A", NO_ACTION: "#4ADE80", WARNING: "#F59E0B", PENALTY: "#EF4444", OVERTURNED: "#3B5BFF", REJECTED: "#94A3B8", OPEN: "#CBD5E1" };
const WORD: Record<string, string> = { LOW: "Low", MEDIUM: "Medium", HIGH: "High", UNVERIFIED: "Needs a person", PENDING: "Not scored yet", CLEARED: "Cleared",
  NO_ACTION: "No action", WARNING: "Warning", PENALTY: "Penalty", OVERTURNED: "Overturned", REJECTED: "Rejected", OPEN: "Still open",
  FACULTY_REMINDER: "Faculty reminders", DEAN_ESCALATION: "Dean alerts", OUTCOME: "Outcome notices", REJECTED_N: "Rejection notices" };

/** A single stacked bar showing the share of each category, then a legend with counts. */
function Split({ data }: { data: Record<string, number> }) {
  const entries = Object.entries(data).filter(([, v]) => v > 0);
  const total = entries.reduce((a, [, v]) => a + v, 0);
  if (!total) return <p className="text-sm text-muted">No data yet.</p>;
  return (
    <div>
      <div className="flex h-3 overflow-hidden rounded-full bg-desk">
        {entries.map(([k, v]) => <span key={k} title={`${WORD[k] ?? k}: ${v}`} style={{ width: `${(v / total) * 100}%`, background: COLORS[k] ?? "#3B5BFF" }} className="h-full first:rounded-l-full last:rounded-r-full" />)}
      </div>
      <ul className="mt-5 grid grid-cols-2 gap-3">
        {entries.map(([k, v]) => (
          <li key={k} className="flex items-center gap-3 rounded-xl border border-rule px-3.5 py-2.5">
            <span className="size-2.5 shrink-0 rounded-full" style={{ background: COLORS[k] ?? "#3B5BFF" }} />
            <span className="min-w-0 flex-1 truncate text-sm text-muted">{WORD[k] ?? k}</span>
            <b className="tnum">{v}</b><span className="tnum w-10 text-right text-xs text-muted">{Math.round((v / total) * 100)}%</span>
          </li>
        ))}
      </ul>
    </div>
  );
}

/** Vertical columns, used for the 7-day view. */
function Columns({ data }: { data: [string, number][] }) {
  const max = Math.max(1, ...data.map(([, v]) => v));
  return (
    <div className="flex h-44 items-end gap-3">
      {data.map(([k, v]) => (
        <div key={k} className="flex h-full flex-1 flex-col items-center gap-2">
          <span className="tnum text-xs font-semibold text-muted">{v}</span>
          <div className="w-full flex-1 rounded-xl bg-desk relative overflow-hidden">
            <div className="absolute inset-x-0 bottom-0 rounded-xl bg-brand transition-[height] duration-700" style={{ height: `${Math.max(v ? 8 : 0, (v / max) * 100)}%` }} />
          </div>
          <span className="text-xs text-muted">{k}</span>
        </div>
      ))}
    </div>
  );
}

function Bars({ data }: { data: Record<string, number> }) {
  const max = Math.max(1, ...Object.values(data));
  const entries = Object.entries(data);
  if (entries.length === 0) return <p className="text-sm text-muted">No data yet.</p>;
  return (
    <ul className="grid gap-3">
      {entries.map(([k, v]) => (
        <li key={k} className="grid grid-cols-[7rem_1fr_2.5rem] items-center gap-3 text-sm">
          <span className="truncate font-medium">{k}</span>
          <span className="h-2.5 rounded-full bg-desk"><span className="block h-full rounded-full bg-brand" style={{ width: `${(v / max) * 100}%` }} /></span>
          <b className="tnum text-right">{v}</b>
        </li>
      ))}
    </ul>
  );
}

export default function AnalyticsPage() {
  const { data, error } = usePolling(api.analytics, 10000);
  const cases = usePolling(api.cases, 10000).data ?? [];
  const checked = cases.filter(c => c.status !== "REJECTED");
  const flaggedN = cases.filter(c => c.riskLevel === "MEDIUM" || c.riskLevel === "HIGH");
  const decidedN = cases.filter(c => c.finalOutcome);
  const upheld = cases.filter(c => c.finalOutcome === "WARNING" || c.finalOutcome === "PENALTY");
  const funnel: [string, number, string][] = [["Submitted", cases.length, "every upload"], ["Checked", checked.length, "readable, compared"], ["Flagged", flaggedN.length, "Medium or High"], ["Decided", decidedN.length, "outcome recorded"], ["Upheld", upheld.length, "warning or penalty"]];
  const buckets: [string, number][] = [["0–9%", 0], ["10–19%", 0], ["20–39%", 0], ["40–59%", 0], ["60%+", 0]];
  checked.forEach(c => { const v = c.similarityScore; if (v == null) return; buckets[v < 10 ? 0 : v < 20 ? 1 : v < 40 ? 2 : v < 60 ? 3 : 4][1]++; });
  const byStudent = Object.values(cases.reduce<Record<string, { name: string; id: string; n: number; max: number; high: number }>>((acc, c) => {
    const k = c.studentId; acc[k] ??= { name: c.studentName, id: k, n: 0, max: 0, high: 0 };
    acc[k].n++; acc[k].max = Math.max(acc[k].max, c.similarityScore ?? 0); if (c.riskLevel === "HIGH") acc[k].high++; return acc;
  }, {})).sort((a, b) => b.high - a.high || b.max - a.max).slice(0, 5);
  const recent = [...cases].sort((a, b) => +new Date(b.updatedAt) - +new Date(a.updatedAt)).slice(0, 6);
  const ago = (d: string) => { const m = Math.round((Date.now() - +new Date(d)) / 60000); return m < 1 ? "just now" : m < 60 ? `${m} min ago` : m < 1440 ? `${Math.round(m / 60)} h ago` : `${Math.round(m / 1440)} d ago`; };
  const mins = data?.avgSecondsToDecision != null ? data.avgSecondsToDecision / 60 : null;
  const flagged = data ? data.flaggedConfirmed + data.flaggedCleared : 0;
  const time = mins == null ? "–" : mins < 1 ? `${Math.round(mins * 60)} s` : mins < 60 ? `${mins.toFixed(1)} min` : `${(mins / 60).toFixed(1)} h`;
  return (
    <div>
      <PageHeader title="Analytics" intro="How cases move through the review process. Updates every few seconds." />
      {error && <Alert>{error}</Alert>}
      {data && (
        <div className="grid gap-6">
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            {([
              [FileStack, "brand", "Submissions", String(data.total), "all time"],
              [CheckCheck, "ok", "Decided", String(data.decided), `${data.total ? Math.round((100 * data.decided) / data.total) : 0}% of submissions`],
              [Timer, "warn", "Average time to decision", time, "upload to recorded outcome"],
              [Users, "pen", "Flags confirmed by people", flagged ? `${Math.round((100 * data.flaggedConfirmed) / flagged)}%` : "–", "Medium/High cases upheld"],
            ] as const).map(([I, tone, l, v, sub]) => (
              <div key={l} className="card card-hover p-5">
                <div className="flex items-center justify-between"><p className="text-sm font-medium text-muted">{l}</p><Chip tone={tone}><I className="size-5" aria-hidden /></Chip></div>
                <p className="tnum mt-3 text-[2.25rem] font-bold leading-none tracking-tight">{v}</p>
                <p className="mt-2 text-xs text-muted">{sub}</p>
              </div>
            ))}
          </div>
          <div className="grid gap-6 lg:grid-cols-2">
            <Panel title="Review priority (DMN)"><Split data={data.byRisk} /></Panel>
            <Panel title="Outcomes"><Split data={data.byOutcome} /></Panel>
            <Panel title="Submissions in the last 7 days"><Columns data={Object.entries(data.submissionsPerDay).map(([d, v]) => [new Date(d).toLocaleDateString(undefined, { weekday: "short" }), v])} /></Panel>
            <Panel title="By course"><Bars data={data.byCourse} /></Panel>
          </div>
          <Panel title="Review funnel">
            <ol className="grid gap-3 md:grid-cols-5">
              {funnel.map(([l, v, d], i) => (
                <li key={l} className="relative rounded-2xl border border-rule p-4">
                  <p className="text-sm font-medium text-muted">{l}</p>
                  <p className="tnum mt-1 text-3xl font-bold tracking-tight">{v}</p>
                  <p className="text-xs text-muted">{d}</p>
                  <div className="mt-3 h-1.5 rounded-full bg-desk"><div className="h-full rounded-full bg-brand" style={{ width: `${funnel[0][1] ? (v / funnel[0][1]) * 100 : 0}%`, opacity: 1 - i * 0.13 }} /></div>
                  {i > 0 && funnel[i - 1][1] > 0 && <span className="absolute right-4 top-4 rounded-full bg-desk px-2 py-0.5 text-xs font-semibold text-muted">{Math.round((v / funnel[i - 1][1]) * 100)}%</span>}
                </li>
              ))}
            </ol>
          </Panel>
          <div className="grid gap-6 lg:grid-cols-2">
            <Panel title="How much was copied">
              <Columns data={buckets} />
              <p className="mt-3 text-sm text-muted">Share of each submission's words that match a source word for word. The DMN table flags 8% and above for review, and 20% and above as High.</p>
            </Panel>
            <Panel title="Students to watch" pad={false}>
              {byStudent.length === 0 ? <p className="p-5 text-sm text-muted">No data yet.</p> : (
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-rule text-muted"><tr><th className="px-5 py-2.5 font-medium">Student</th><th className="px-3 py-2.5 text-right font-medium">Cases</th><th className="px-3 py-2.5 text-right font-medium">High</th><th className="px-5 py-2.5 text-right font-medium">Highest copied</th></tr></thead>
                  <tbody className="divide-y divide-rule">{byStudent.map(s => (
                    <tr key={s.id} className="hover:bg-brand-soft/40"><td className="px-5 py-2.5"><span className="font-semibold">{s.name}</span><span className="block text-xs text-muted">{s.id}</span></td><td className="tnum px-3 text-right">{s.n}</td><td className="tnum px-3 text-right">{s.high ? <span className="font-bold text-pen">{s.high}</span> : 0}</td><td className="tnum px-5 text-right font-semibold">{s.max}%</td></tr>
                  ))}</tbody>
                </table>
              )}
            </Panel>
          </div>
          <Panel title="Recent activity" pad={false}>
            <ul className="divide-y divide-rule">{recent.map(c => (
              <li key={c.id}><Link to={`/app/cases/${c.id}`} className="flex flex-wrap items-center gap-x-4 gap-y-1 px-5 py-3 transition-colors hover:bg-brand-soft/40">
                <span className="min-w-0 flex-1"><span className="block truncate font-semibold">{c.fileName}</span><span className="text-sm text-muted">{c.studentName}, {c.id}</span></span>
                <Badge value={c.riskLevel} /><Badge value={c.finalOutcome ?? c.status} /><span className="w-24 text-right text-sm text-muted">{ago(c.updatedAt)}</span>
              </Link></li>
            ))}</ul>
          </Panel>
          <Panel title="Workflow events">
            <div className="grid grid-cols-2 gap-3 md:grid-cols-5">
              {([[BellRing, "Faculty reminders", data.notifications.FACULTY_REMINDER ?? 0], [AlarmClock, "Dean alerts (board late)", data.notifications.DEAN_ESCALATION ?? 0],
                [Gavel, "Auto-escalated to board", data.autoEscalations], [ServerCrash, "Checked by hand (outage)", data.analysisOutages], [RefreshCcw, "Earlier cases re-checked", data.peerRechecks]] as const).map(([I, l, v]) => (
                <div key={l} className="rounded-2xl border border-rule p-4 transition-colors duration-200 hover:border-brand/40 hover:bg-brand-soft/40">
                  <I className="size-5 text-brand" aria-hidden />
                  <p className="tnum mt-3 text-2xl font-bold">{v}</p>
                  <p className="mt-0.5 text-xs text-muted">{l}</p>
                </div>
              ))}
            </div>
            <p className="mt-4 text-sm text-muted">"Flags confirmed by people" counts Medium and High cases that ended in a warning or penalty, out of all decided Medium and High cases. A low value means the thresholds may be too strict.</p>
          </Panel>
        </div>
      )}
    </div>
  );
}
