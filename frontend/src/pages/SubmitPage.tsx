import { useState } from "react";
import { Link } from "react-router-dom";
import { api, type Decisions, type Measurements, type Span } from "../api/client";
import { usePolling } from "../api/usePolling";
import { useAuth } from "../auth";
import Dropzone from "../components/Dropzone";
import EvidenceReport from "../components/EvidenceReport";
import ReferenceBuilder from "../components/ReferenceBuilder";
import { Alert, Field, PageHeader, Panel, btnPrimary, btnSecondary, inputCls } from "../components/ui";

type Result = { m: Measurements; d?: Decisions; sha: string; text: string; spans: Span[] };

export default function SubmitPage() {
  const { user } = useAuth();
  const status = usePolling(api.status, 10000);
  const down = status.data?.analysisService === "DOWN";
  const [file, setFile] = useState<File | null>(null);
  const [course, setCourse] = useState("18CSC302J");
  const [refs, setRefs] = useState<string[]>([]);
  const [busy, setBusy] = useState<null | "check" | "submit">(null);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<Result | null>(null);
  const [started, setStarted] = useState<string | null>(null);

  function form() {
    const f = new FormData();
    if (file) f.append("file", file);
    f.append("courseCode", course);
    refs.forEach(r => f.append("references", r));
    return f;
  }
  async function run(kind: "check" | "submit") {
    if (!file) { setError("Choose your assignment file first."); return; }
    setBusy(kind); setError(null); setResult(null); setStarted(null);
    try {
      if (kind === "check") {
        const r = await api.analyze(form());
        setResult({ m: r.measurements, d: r.decisions, sha: r.sha256, text: r.text, spans: r.spans });
      } else {
        const s = await api.submit(form());
        setStarted(s.documentId);
        setFile(null);
      }
    } catch (e) { setError((e as Error).message); }
    finally { setBusy(null); }
  }

  return (
    <div>
      <PageHeader title="Submit an assignment" intro={`Submitting as ${user?.displayName} (${user?.studentId}). Your file is compared with the course reading list and other students' submissions.`} />
      {down && <div className="mb-6"><Alert kind="warn"><b>Automatic checking is down right now.</b> You can still submit. A faculty member will check your work by hand and the result appears in My submissions.</Alert></div>}

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1.6fr)_minmax(0,1fr)]">
        <Panel>
          <form className="grid gap-6" onSubmit={e => { e.preventDefault(); run("submit"); }}>
            <Dropzone file={file} onFile={f => { setFile(f); setResult(null); setStarted(null); }} />
            <Field label="Course code"><input className={`${inputCls} max-w-xs`} value={course} onChange={e => setCourse(e.target.value)} required /></Field>
            <ReferenceBuilder onChange={setRefs} />
            <div className="flex flex-wrap gap-3 border-t border-rule pt-5">
              <button type="submit" className={btnPrimary} disabled={busy !== null}>{busy === "submit" ? "Submitting..." : "Submit assignment"}</button>
              <button type="button" className={btnSecondary} disabled={busy !== null || down} onClick={() => run("check")}>{busy === "check" ? "Checking..." : "Check first, without submitting"}</button>
            </div>
          </form>
        </Panel>
        <Panel title="What happens after you submit">
          <ol className="grid gap-5">
            {[
              ["Your text is read", "Quotations and your reference list are set aside."],
              ["It is compared", "Five-word stretches and reworded sentences are matched against the reading list and other submissions."],
              ["Rules set a priority", "Low is cleared automatically. Medium goes to faculty, High to the integrity board."],
              ["A person decides", "A reviewer may send you a question here before deciding. You can appeal a warning or penalty."],
            ].map(([t, d], i) => (
              <li key={t} className="relative grid grid-cols-[2.25rem_1fr] gap-3">
                {i < 3 && <span aria-hidden className="absolute left-[1.05rem] top-9 h-[calc(100%-1.25rem)] w-px bg-rule" />}
                <span className="grid size-9 place-items-center rounded-full bg-brand-soft text-sm font-bold text-brand ring-4 ring-paper">{i + 1}</span>
                <span><span className="block font-semibold">{t}</span><span className="text-sm text-muted">{d}</span></span>
              </li>
            ))}
          </ol>
        </Panel>
      </div>

      <div className="mt-6 grid gap-6">
        {error && <Alert>{error}</Alert>}
        {started && <Alert kind="ok"><b>Submitted.</b> Your case number is <b>{started}</b>. {down ? "A faculty member will check it by hand." : "The check takes a few seconds."}{" "}<Link className="font-semibold underline" to={`/app/cases/${started}`}>Follow your case</Link></Alert>}
        {result && <Panel title="Check result (not submitted)"><EvidenceReport m={result.m} decisions={result.d} sha={result.sha} text={result.text} spans={result.spans} /></Panel>}
      </div>
    </div>
  );
}
