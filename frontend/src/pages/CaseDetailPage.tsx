import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import { ArrowLeft, Check } from "lucide-react";
import { api } from "../api/client";
import { usePolling } from "../api/usePolling";
import { useAuth } from "../auth";
import EvidenceReport from "../components/EvidenceReport";
import StudentHistory from "../components/StudentHistory";
import { Alert, Badge, Field, Panel, btnPrimary, inputCls } from "../components/ui";

const STEPS: [string, string][] = [["SUBMITTED", "Submitted"], ["ANALYSING", "Being checked"], ["ANALYSED", "Checked"], ["IN_REVIEW", "With a reviewer"], ["RECORDED", "Decision recorded"], ["CLOSED", "Closed"]];
const EVENT: Record<string, string> = {
  CASE_SUBMITTED: "Assignment submitted", CASE_INITIALIZED: "Case opened in the workflow", TEXT_PARSED: "Text read and comparison documents listed",
  EVIDENCE_VERIFIED: "Comparison finished", OUTCOME_RECORDED: "Outcome recorded", NOTIFICATION_OUTCOME: "Student notified",
  NOTIFICATION_REJECTED: "Rejection sent", NOTIFICATION_FACULTY_REMINDER: "Reviewer reminded", NOTIFICATION_DEAN_ESCALATION: "Escalated to the dean",
  CLARIFICATION_TIMEOUT: "Student did not answer in time", APPEAL_DECIDED: "Appeal decided", SIS_SYNC_FAILED: "Student record system unreachable",
  ANALYSIS_UNAVAILABLE: "Automatic checking unavailable, sent for a manual check",
  FACULTY_TIMEOUT: "Faculty review not completed in time: escalated to the board automatically",
  PEER_MATCH: "Matches an earlier submission by another student", RECHECK_STARTED: "Checked again because a later submission matches it",
};
const label = (t: string) => EVENT[t] ?? t.replace(/^REVIEW_/, "Review: ").replace(/_/g, " ").toLowerCase().replace(/^\w/, c => c.toUpperCase());

export default function CaseDetailPage() {
  const { user } = useAuth();
  const { id = "" } = useParams();
  const details = usePolling(() => api.caseDetails(id), 4000, [id]);
  const report = usePolling(() => api.report(id), 30000, [id]);
  const [reason, setReason] = useState("");
  const [msg, setMsg] = useState<{ kind: "ok" | "error"; text: string } | null>(null);
  const c = details.data?.case;

  async function appeal() {
    try { await api.appeal(id, reason); setMsg({ kind: "ok", text: "Appeal sent. An independent reviewer on the integrity board will look at it." }); setReason(""); details.refresh(); }
    catch (e) { setMsg({ kind: "error", text: (e as Error).message }); }
  }
  if (details.error && !c) return <Alert>{details.error}</Alert>;
  if (!c) return <p className="text-muted">Loading case...</p>;
  const at = STEPS.findIndex(([s]) => s === (c.status === "APPEALED" ? "RECORDED" : c.status));
  const canAppeal = user?.role === "STUDENT" && (c.finalOutcome === "WARNING" || c.finalOutcome === "PENALTY") && c.status === "RECORDED";
  const manual = details.data!.timeline.some(a => a.eventType === "ANALYSIS_UNAVAILABLE");

  return (
    <div className="grid gap-6">
      <div>
        <Link to="/app/cases" className="inline-flex items-center gap-1.5 text-sm font-semibold text-muted hover:text-ink"><ArrowLeft className="size-4" />{user?.role === "STUDENT" ? "My submissions" : "All cases"}</Link>
        <div className="mt-3 flex flex-wrap items-end justify-between gap-3">
          <div>
            <h1 className="text-4xl font-semibold">{c.fileName}</h1>
            <p className="mt-1 text-muted">{c.studentName} ({c.studentId}), {c.courseCode}, case {c.id}</p>
          </div>
          <Badge value={c.status} />
        </div>
      </div>

      {manual && <Alert kind="warn">Automatic checking was unavailable for this submission, so a faculty member checks it by hand.</Alert>}

      {c.status === "REJECTED"
        ? <Alert>This submission was rejected before review. The reason is in the timeline below.</Alert>
        : <Panel>
            <ol aria-label="Case progress" className="grid grid-cols-2 gap-y-5 sm:grid-cols-6">
              {STEPS.map(([s, l], i) => (
                <li key={s} aria-current={i === at ? "step" : undefined} className="flex items-center gap-2 pr-2 text-sm">
                  <span className={`grid size-6 shrink-0 place-items-center rounded-full text-xs font-bold ${i < at ? "bg-brand text-paper" : i === at ? "bg-citron text-brand-deep ring-2 ring-brand" : "bg-desk text-muted"}`}>{i < at ? <Check className="size-3.5" /> : i + 1}</span>
                  <span className={i <= at ? "font-semibold" : "text-muted"}>{l}</span>
                </li>
              ))}
            </ol>
          </Panel>}

      <div className="grid grid-cols-2 gap-4 md:grid-cols-5">
        {[
          ["Priority", <Badge key="r" value={c.riskLevel} />],
          ["Copied", c.similarityScore != null ? `${c.similarityScore}%` : "Not yet"],
          ["Reworded", c.paraphraseScore != null ? `${c.paraphraseScore}%` : "Not yet"],
          ["AI-writing signal", c.aiHeuristicScore != null ? String(c.aiHeuristicScore) : "Not yet"],
          ["Outcome", <Badge key="o" value={c.finalOutcome} />],
        ].map(([l, v]) => (
          <div key={l as string} className="card px-4 py-3.5">
            <p className="text-sm text-muted">{l}</p>
            <div className="tnum mt-1 text-lg font-semibold">{v}</div>
          </div>
        ))}
      </div>

      {canAppeal && (
        <Panel title="Appeal this outcome">
          <div className="grid max-w-2xl gap-3">
            <Field label="Why should this outcome be reviewed again?" hint="The appeal window is open for 3 minutes in this demo.">
              <textarea className={inputCls} rows={4} value={reason} onChange={e => setReason(e.target.value)} />
            </Field>
            <div><button className={btnPrimary} onClick={appeal} disabled={reason.trim().length < 10}>Send appeal</button></div>
            {msg && <Alert kind={msg.kind}>{msg.text}</Alert>}
          </div>
        </Panel>
      )}

      {user?.role !== "STUDENT" && <StudentHistory studentId={c.studentId} exclude={c.id} />}

      <Panel title="The submission, marked">
        {report.data ? <EvidenceReport m={report.data.measurements} sha={c.sha256} text={report.data.text} spans={report.data.spans} style={user?.role !== "STUDENT" ? report.data.style : undefined} />
          : report.error ? <Alert>{report.error}</Alert> : <p className="text-muted">Loading the marked submission...</p>}
      </Panel>

      <div className="grid gap-6 lg:grid-cols-2">
        <Panel title="What happened">
          <ol className="relative ml-1.5 border-l-2 border-rule">
            {details.data!.timeline.map(a => (
              <li key={a.id} className="relative mb-5 pl-6 last:mb-0">
                <span aria-hidden className="absolute -left-[7px] top-1.5 size-3 rounded-full border-2 border-brand bg-paper" />
                <p className="font-semibold">{label(a.eventType)}</p>
                <p className="text-sm text-muted">{new Date(a.createdAt).toLocaleString()}, by {a.actor}</p>
                {a.detail && <p className="mt-1 text-sm">{a.detail}</p>}
              </li>
            ))}
          </ol>
        </Panel>
        <Panel title="Matches by source">
          {details.data!.evidence.length === 0 ? <p className="text-muted">No source matched.</p> : (
            <table className="w-full text-left text-sm">
              <thead className="text-muted"><tr><th className="pb-2 font-medium">Source</th><th className="pb-2 text-right font-medium">Matching windows</th><th className="pb-2 text-right font-medium">Reworded sentences</th></tr></thead>
              <tbody className="tnum">{details.data!.evidence.map(e => <tr key={e.id} className="border-t border-rule"><td className="py-2.5">{e.sourceName}<span className="block text-muted">{e.sourceKind === "PEER" ? "another student's submission" : "reading list"}</span></td><td className="py-2.5 text-right">{e.matchedWindows}</td><td className="py-2.5 text-right">{e.paraphraseSentences}</td></tr>)}</tbody>
            </table>
          )}
          {details.data!.notifications.length > 0 && <>
            <h3 className="mb-2 mt-6 font-semibold">Messages sent</h3>
            <ul className="space-y-2 text-sm">{details.data!.notifications.map(n => <li key={n.id}><b>{n.subject}</b><span className="block text-muted">to {n.recipient}, delivered in the portal inbox</span></li>)}</ul>
          </>}
        </Panel>
      </div>
    </div>
  );
}
