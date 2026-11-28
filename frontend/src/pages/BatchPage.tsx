import { useRef, useState } from "react";
import { Link } from "react-router-dom";
import { FileText, FolderUp, X } from "lucide-react";
import { api, type BatchResult } from "../api/client";
import { Alert, Badge, Field, PageHeader, Panel, btnPrimary, btnSecondary, inputCls } from "../components/ui";

const ACCEPT = [".pdf", ".docx", ".txt"];

export default function BatchPage() {
  const input = useRef<HTMLInputElement>(null);
  const [files, setFiles] = useState<File[]>([]);
  const [course, setCourse] = useState("18CSC302J");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<BatchResult | null>(null);

  function add(list: FileList | null) {
    if (!list) return;
    const ok = Array.from(list).filter(f => ACCEPT.includes(f.name.slice(f.name.lastIndexOf(".")).toLowerCase()) && f.size <= 10 * 1024 * 1024);
    setFiles(prev => [...prev, ...ok.filter(f => !prev.some(p => p.name === f.name))]);
    setResult(null);
  }
  async function run() {
    setBusy(true); setError(null); setResult(null);
    try {
      const form = new FormData();
      files.forEach(f => form.append("files", f));
      form.append("courseCode", course);
      setResult(await api.batch(form));
      setFiles([]);
    } catch (e) { setError((e as Error).message); }
    finally { setBusy(false); }
  }
  const who = (name: string) => { const b = name.replace(/\.[^.]+$/, ""); const i = b.indexOf("_"); return i > 0 ? `${b.slice(0, i).toUpperCase()}, ${b.slice(i + 1).replace(/_/g, " ")}` : "Register number not in file name"; };

  return (
    <div className="max-w-4xl">
      <PageHeader title="Batch upload" intro={<>Check a whole class at once. Name each file <b className="text-ink">RegisterNumber_Name</b>, for example <b className="text-ink">SRM-2026-031_Priya_Sharma.pdf</b>. Every file becomes a normal case, and the files are also compared with each other.</>} />
      <Panel>
        <div className="grid gap-5">
          <div onDragOver={e => e.preventDefault()} onDrop={e => { e.preventDefault(); add(e.dataTransfer.files); }}
            className="flex flex-col items-center justify-center rounded-xl border-2 border-dashed border-edge/70 bg-desk/50 p-8 text-center">
            <FolderUp aria-hidden className="mb-3 size-8 text-brand" strokeWidth={1.5} />
            <p className="font-semibold">Drop the class's files here</p>
            <p className="mb-4 text-sm text-muted">PDF, Word or text, up to 10 MB each.</p>
            <input ref={input} type="file" multiple accept={ACCEPT.join(",")} className="sr-only" aria-label="Choose files" onChange={e => { add(e.target.files); e.target.value = ""; }} />
            <button type="button" className={btnSecondary} onClick={() => input.current?.click()}>Choose files</button>
          </div>
          {files.length > 0 && (
            <ul className="divide-y divide-rule rounded-lg border border-rule">
              {files.map(f => (
                <li key={f.name} className="flex items-center gap-3 px-4 py-2.5 text-sm">
                  <FileText aria-hidden className="size-4 text-muted" />
                  <span className="min-w-0 flex-1"><span className="block truncate font-semibold">{f.name}</span><span className="text-muted">{who(f.name)}</span></span>
                  <button type="button" aria-label={`Remove ${f.name}`} className="rounded p-1 text-muted hover:text-pen" onClick={() => setFiles(files.filter(x => x !== f))}><X className="size-4" /></button>
                </li>
              ))}
            </ul>
          )}
          <Field label="Course code"><input className={`${inputCls} max-w-xs`} value={course} onChange={e => setCourse(e.target.value)} /></Field>
          <div><button className={btnPrimary} disabled={busy || files.length === 0} onClick={run}>{busy ? `Checking ${files.length} files...` : `Check ${files.length || ""} file${files.length === 1 ? "" : "s"}`}</button></div>
        </div>
      </Panel>
      {error && <div className="mt-4"><Alert>{error}</Alert></div>}
      {result && (
        <Panel title={`${result.started} of ${result.files} started`} className="mt-6" pad={false}>
          <table className="w-full text-left text-[0.9375rem]">
            <thead className="border-b border-rule bg-desk/60 text-sm text-muted"><tr><th className="px-5 py-2.5 font-medium">File</th><th className="px-5 py-2.5 font-medium">Student</th><th className="px-5 py-2.5 font-medium">Result</th></tr></thead>
            <tbody className="divide-y divide-rule">
              {result.results.map(r => (
                <tr key={r.file}>
                  <td className="px-5 py-3">{r.file}</td>
                  <td className="px-5 py-3">{r.studentName}<span className="block text-sm text-muted">{r.studentId}</span></td>
                  <td className="px-5 py-3">{r.documentId ? <Link className="font-semibold text-brand hover:underline" to={`/app/cases/${r.documentId}`}>Case {r.documentId}</Link> : <><Badge value="REJECTED" /> <span className="text-sm text-muted">{r.reason}</span></>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </Panel>
      )}
    </div>
  );
}
