import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { CheckCheck, ChevronRight, FileSearch, Gavel, Inbox } from "lucide-react";
import { api, parseVar, type Task } from "../api/client";
import { usePolling } from "../api/usePolling";
import { useAuth } from "../auth";
import EvidenceReport from "../components/EvidenceReport";
import MarkedScript from "../components/MarkedScript";
import StudentHistory from "../components/StudentHistory";
import { Alert, Badge, Empty, Field, PageHeader, Panel, btnPrimary, inputCls } from "../components/ui";

type Spec = { fields: { key: string; label: string; type: "radio" | "text" | "number"; options?: [string, string][]; required?: boolean; showIf?: (v: Record<string, unknown>) => boolean }[] };

/** One form per user task, mirroring the deployed Camunda forms (same variable keys). */
export function specFor(t: Pick<Task, "elementId" | "processId">): Spec {
  switch (t.elementId) {
    case "Task_FacultyReview":
      if (t.processId === "AIAcademicIntegrityProcess") return { fields: [{ key: "decisionReason", label: "Decision reason", type: "text", required: true }] };
      return { fields: [
        { key: "facultyDecision", label: "Decision", type: "radio", required: true, options: [["DISMISS", "Dismiss: no misconduct"], ["CLARIFY", "Ask the student to clarify"], ["ESCALATE", "Escalate to the integrity officer"]] },
        { key: "clarificationQuestion", label: "Question for the student", type: "text", required: true, showIf: v => v.facultyDecision === "CLARIFY" },
        { key: "decisionReason", label: "Decision reason", type: "text", required: true }] };
    case "Task_Clarify": return { fields: [{ key: "clarificationResponse", label: "Your answer", type: "text", required: true }] };
    case "Task_ReviewItem": return { fields: [
      { key: "itemFinding", label: "Finding", type: "radio", required: true, options: [["CONFIRMED", "Confirmed: copied without attribution"], ["NOT_CONFIRMED", "Not confirmed: acceptable use"], ["UNCLEAR", "Unclear"]] },
      { key: "itemNote", label: "Note", type: "text" }] };
    case "Task_BoardDecision": return { fields: [
      { key: "boardDecision", label: "Decision", type: "radio", required: true, options: [["NO_ACTION", "No action"], ["WARNING", "Formal warning"], ["PENALTY", "Academic penalty"]] },
      { key: "boardReason", label: "Reason", type: "text", required: true }] };
    case "Task_AppealReview": return { fields: [
      { key: "appealDecision", label: "Appeal decision", type: "radio", required: true, options: [["UPHOLD", "Uphold the original outcome"], ["OVERTURN", "Overturn the outcome"]] },
      { key: "appealNote", label: "Note", type: "text", required: true }] };
    case "Task_Manual": case "Task_AdminManualScan": return { fields: [
      { key: "similarityScore", label: "Similarity score (0-100)", type: "number", required: true },
      { key: "aiHeuristicScore", label: "AI heuristic score (0-100)", type: "number", required: true },
      { key: "manualCheckNotes", label: "Reviewer notes", type: "text", required: true }] };
    default: return { fields: [] };
  }
}

export function TaskForm({ task, onDone }: { task: Task; onDone: () => void }) {
  const spec = specFor(task);
  const [values, setValues] = useState<Record<string, unknown>>({});
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const visible = spec.fields.filter(f => !f.showIf || f.showIf(values));
  const missing = visible.filter(f => f.required && (values[f.key] === undefined || values[f.key] === ""));
  async function submit() {
    setBusy(true); setError(null);
    try {
      const out: Record<string, unknown> = {};
      visible.forEach(f => { if (values[f.key] !== undefined) out[f.key] = values[f.key]; });
      await api.complete(task.key, out);
      onDone();
    } catch (e) { setError((e as Error).message); }
    finally { setBusy(false); }
  }
  return (
    <form className="grid gap-5" onSubmit={e => { e.preventDefault(); submit(); }}>
      {visible.map(f => f.type === "radio" ? (
        <fieldset key={f.key} className="grid gap-2">
          <legend className="mb-1 text-sm font-semibold">{f.label}</legend>
          {f.options!.map(([v, l]) => (
            <label key={v} className={`lift flex cursor-pointer items-center gap-3 rounded-lg border px-3.5 py-3 ${values[f.key] === v ? "border-brand bg-brand-soft" : "border-rule hover:border-ink"}`}>
              <input type="radio" className="size-4 accent-[#1E3A5F]" name={`${task.key}-${f.key}`} value={v} checked={values[f.key] === v} onChange={() => setValues({ ...values, [f.key]: v })} /> {l}
            </label>
          ))}
        </fieldset>
      ) : (
        <Field key={f.key} label={f.label}>
          {f.type === "number"
            ? <input type="number" min={0} max={100} className={inputCls} value={(values[f.key] as number | undefined) ?? ""} onChange={e => setValues({ ...values, [f.key]: e.target.value === "" ? undefined : Number(e.target.value) })} />
            : <textarea rows={3} className={inputCls} value={(values[f.key] as string | undefined) ?? ""} onChange={e => setValues({ ...values, [f.key]: e.target.value })} />}
        </Field>
      ))}
      {spec.fields.length === 0 && <p className="text-muted">Nothing to fill in for this task.</p>}
      {error && <Alert>{error}</Alert>}
      <div><button type="submit" className={btnPrimary} disabled={busy || missing.length > 0}>{busy ? "Saving..." : task.elementId === "Task_Clarify" ? "Send answer" : "Record decision"}</button></div>
    </form>
  );
}

const TITLE: Record<string, [string, string]> = {
  STUDENT: ["Questions for me", "When a reviewer needs to hear from you before deciding, the question appears here."],
  FACULTY: ["Review queue", "Cases waiting for you, including manual checks when automatic checking is down. New tasks appear a few seconds after the workflow creates them."],
  BOARD: ["Board decisions", "High-priority cases, evidence items and appeals waiting for the integrity board."],
};
const ago = (iso: string) => { const m = Math.round((Date.now() - new Date(iso).getTime()) / 60000); return isNaN(m) ? "" : m < 1 ? "just now" : m < 60 ? `${m} min ago` : `${Math.round(m / 60)} h ago`; };

export default function InboxPage() {
  const { user } = useAuth();
  const role = user?.role ?? "STUDENT";
  const { data, error, loading, refresh } = usePolling(api.tasks, 5000);
  const [selected, setSelected] = useState<string | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const [finished, setFinished] = useState<string[]>([]);
  const tasks = (data ?? []).filter(t => !finished.includes(t.key));
  const task = tasks.find(t => t.key === selected) ?? null;
  const v = (k: string) => parseVar(task?.variables[k]);
  const docId = task ? String(v("documentId") ?? "") : "";
  const [rep, setRep] = useState<Awaited<ReturnType<typeof api.report>> | null>(null);
  useEffect(() => { setRep(null); if (docId && role !== "STUDENT") api.report(docId).then(setRep).catch(() => setRep(null)); }, [docId, role]);
  const risk = v("riskAssessment") as { riskLevel?: string } | undefined;
  const manual = task?.elementId === "Task_Manual" || task?.elementId === "Task_AdminManualScan";
  const [title, intro] = TITLE[role];

  return (
    <div>
      <PageHeader title={title} intro={intro} />
      {done && <div className="mb-4"><Alert kind="ok">{done}</Alert></div>}
      <div className="grid items-start gap-6 lg:grid-cols-[22rem_minmax(0,1fr)]">
        <Panel className="lg:sticky lg:top-6" title={`Waiting for you (${tasks.length})`} aside={<button className="text-sm font-semibold text-brand hover:underline" onClick={refresh}>Refresh</button>} pad={false}>
          {error && <div className="p-4"><Alert>{error}</Alert></div>}
          {loading && !data && <p className="p-5 text-muted">Loading tasks...</p>}
          {data && tasks.length === 0 && <div className="grid place-items-center gap-2 p-8 text-center"><span className="grid size-12 place-items-center rounded-2xl bg-[#E8F6EE] text-ok"><CheckCheck className="size-6" aria-hidden /></span><p className="font-semibold">All caught up</p><p className="text-sm text-muted">Nothing is waiting for you right now.</p></div>}
          <ul className="divide-y divide-rule lg:max-h-[calc(100dvh-17rem)] lg:overflow-y-auto">
            {tasks.map(t => (
              <li key={t.key}>
                <button onClick={() => { setSelected(t.key); setDone(null); }} aria-current={t.key === selected}
                  className={`lift flex w-full items-center gap-3 px-4 py-3.5 text-left ${t.key === selected ? "bg-brand-soft" : "hover:bg-desk/60"}`}>
                  <span className={`grid size-9 shrink-0 place-items-center rounded-xl ${t.elementId.includes("Board") || t.elementId.includes("Appeal") ? "bg-[#FDECEC] text-pen" : t.elementId.includes("Manual") ? "bg-[#FDF3E3] text-warn" : "bg-brand-soft text-brand"}`}>{t.elementId.includes("Board") ? <Gavel className="size-4" aria-hidden /> : <FileSearch className="size-4" aria-hidden />}</span>
                  <span className="min-w-0 flex-1">
                    <span className={`block font-semibold ${t.key === selected ? "text-brand" : ""}`}>{t.name}</span>
                    <span className="block truncate text-sm text-muted">{role === "STUDENT" ? String(parseVar(t.variables.fileName) ?? "") : String(parseVar(t.variables.studentName) ?? "")}, {ago(t.created)}</span>
                  </span>
                  <ChevronRight aria-hidden className="size-4 text-muted" />
                </button>
              </li>
            ))}
          </ul>
        </Panel>

        <div className="min-w-0">
          {!task && <div className="card grid place-items-center gap-3 px-6 py-16 text-center lg:min-h-[calc(100dvh-13.5rem)] lg:content-center"><span className="grid size-14 place-items-center rounded-2xl bg-brand-soft text-brand"><Inbox className="size-7" aria-hidden /></span><p className="text-lg font-semibold">Choose a task</p><p className="max-w-sm text-sm text-muted">Pick an item on the left to see the marked submission, the student history and the decision form.</p></div>}
          {task && (
            <div className="grid gap-6">
              <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
                <h2 className="text-2xl font-semibold">{task.name}</h2>
                {role !== "STUDENT" && risk?.riskLevel && <Badge value={risk.riskLevel} />}
                {docId && <Link className="ml-auto text-sm font-semibold text-brand hover:underline" to={`/app/cases/${docId}`}>Open the full case</Link>}
              </div>
              <p className="-mt-4 text-muted">{String(v("studentName") ?? "")} ({String(v("studentId") ?? "")}), {String(v("fileName") ?? "")}</p>

              {manual && <Alert kind="warn"><b>Automatic checking was unavailable for this submission.</b> Read the text below, compare it with the reference library, and enter your own scores. The same decision rules then route the case.</Alert>}
              {v("evidenceItem") ? <Panel title="Evidence item to judge"><p className="font-serif text-lg">{String(v("evidenceItem"))}</p></Panel> : null}
              {v("clarificationQuestion") ? <Panel title="Question from the reviewer"><p className="text-lg">{String(v("clarificationQuestion"))}</p></Panel> : null}
              {v("clarificationResponse") ? <p><b>Student's answer: </b>{String(v("clarificationResponse"))}</p> : null}
              {v("appealReason") ? <p><b>Appeal reason: </b>{String(v("appealReason"))} (outcome under appeal: {String(v("finalOutcome"))})</p> : null}

              <Panel title={role === "STUDENT" ? "Your answer" : "Your decision"}>
                <p className="mb-4 text-sm text-muted">Recorded as {user?.displayName}.</p>
                <TaskForm key={task.key} task={task} onDone={() => { setDone(role === "STUDENT" ? "Answer sent. The reviewer will see it in their queue." : `Decision recorded: ${task.name}.`); setFinished(f => [...f, task.key]); setSelected(null); setTimeout(refresh, 1500); }} />
              </Panel>

              {role !== "STUDENT" && v("studentId") ? <StudentHistory studentId={String(v("studentId"))} exclude={docId} /> : null}

              {role !== "STUDENT" && (
                <Panel title={manual ? "The submitted text" : "The submission, marked"}>
                  {!rep ? <p className="text-muted">Loading the submission...</p>
                    : manual ? <MarkedScript text={rep.text} spans={[]} legend={false} />
                    : <EvidenceReport m={rep.measurements} text={rep.text} spans={rep.spans} style={rep.style} />}
                </Panel>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
