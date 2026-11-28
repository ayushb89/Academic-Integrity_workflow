import { useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { FileText, Search } from "lucide-react";
import { api } from "../api/client";
import { usePolling } from "../api/usePolling";
import { useAuth } from "../auth";
import { Alert, Badge, Empty, PageHeader, inputCls } from "../components/ui";

const FILTERS: [string, string][] = [["ALL", "All"], ["OPEN", "In progress"], ["HIGH", "High priority"], ["DONE", "Decided"]];

export default function CasesPage() {
  const { user } = useAuth();
  const mine = user?.role === "STUDENT";
  const { data, error, loading } = usePolling(api.cases, 5000);
  const [q, setQ] = useState("");
  const [filter, setFilter] = useState("ALL");
  const rows = useMemo(() => (data ?? []).filter(c => {
    const done = ["RECORDED", "CLOSED", "REJECTED"].includes(c.status);
    if (filter === "OPEN" && done) return false;
    if (filter === "DONE" && !done) return false;
    if (filter === "HIGH" && c.riskLevel !== "HIGH") return false;
    const s = `${c.id} ${c.studentName} ${c.studentId} ${c.fileName}`.toLowerCase();
    return s.includes(q.toLowerCase());
  }), [data, q, filter]);

  return (
    <div>
      <PageHeader title={mine ? "My submissions" : "All cases"} intro={mine ? "Everything you have submitted. This page updates on its own." : "Every submission and where it stands. This page updates on its own."} />
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <div className="relative w-full max-w-xs">
          <Search aria-hidden className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted" />
          <input aria-label="Search cases" placeholder={mine ? "Search by file or case" : "Search by student, file or case"} className={`${inputCls} pl-9`} value={q} onChange={e => setQ(e.target.value)} />
        </div>
        <div role="group" aria-label="Filter cases" className="flex flex-wrap gap-1.5">
          {FILTERS.map(([v, l]) => (
            <button key={v} aria-pressed={filter === v} onClick={() => setFilter(v)}
              className={`press rounded-full border px-3 py-1.5 text-sm font-semibold ${filter === v ? "border-brand bg-brand text-paper" : "border-rule bg-paper hover:border-ink"}`}>{l}</button>
          ))}
        </div>
      </div>
      {error && <Alert>{error}</Alert>}
      {loading && !data && <p className="text-muted">Loading cases...</p>}
      {data && data.length === 0 && <Empty title="No submissions yet">{mine && <Link className="font-semibold text-brand underline" to="/app/submit">Submit your first assignment</Link>}</Empty>}
      {data && data.length > 0 && (
        <div className="overflow-x-auto card">
          <table className="w-full min-w-[46rem] text-left text-[0.9375rem]">
            <thead className="border-b border-rule bg-desk/60 text-sm text-muted">
              <tr>
                <th className="px-5 py-3 font-medium">Submission</th>
                {!mine && <th className="px-5 py-3 font-medium">Student</th>}
                <th className="px-5 py-3 font-medium">Status</th><th className="px-5 py-3 font-medium">Priority</th>
                <th className="px-5 py-3 text-right font-medium">Copied</th><th className="px-5 py-3 font-medium">Outcome</th><th className="px-5 py-3 font-medium">Updated</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-rule">
              {rows.map(c => (
                <tr key={c.id} className="transition-colors duration-150 hover:bg-brand-soft/40">
                  <td className="px-5 py-3.5"><div className="flex items-center gap-3"><span className="grid size-10 shrink-0 place-items-center rounded-xl bg-brand-soft text-brand"><FileText className="size-5" aria-hidden /></span><div className="min-w-0"><Link className="block truncate font-semibold text-ink hover:text-brand" to={`/app/cases/${c.id}`}>{c.fileName}</Link><span className="block text-sm text-muted">{c.id}</span></div></div></td>
                  {!mine && <td className="px-5 py-3.5"><div className="flex items-center gap-2.5"><span aria-hidden className="grid size-8 shrink-0 place-items-center rounded-full bg-desk text-xs font-bold text-muted">{c.studentName.split(/\s+/).map(w => w[0]).slice(0, 2).join("")}</span><span>{c.studentName}<span className="block text-sm text-muted">{c.studentId}</span></span></div></td>}
                  <td className="px-5 py-3.5"><Badge value={c.status} /></td>
                  <td className="px-5 py-3.5"><Badge value={c.riskLevel} /></td>
                  <td className="tnum px-5 py-3.5 text-right">{c.similarityScore != null ? `${c.similarityScore}%` : "–"}</td>
                  <td className="px-5 py-3.5"><Badge value={c.finalOutcome} /></td>
                  <td className="px-5 py-3.5 text-sm text-muted">{new Date(c.updatedAt).toLocaleString()}</td>
                </tr>
              ))}
              {rows.length === 0 && <tr><td colSpan={7} className="px-5 py-8 text-center text-muted">No case matches this search.</td></tr>}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
