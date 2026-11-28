import { useRef, useState, type DragEvent } from "react";
import { FileText, Upload, X } from "lucide-react";

// Adapted from the 21st.dev "File Dropzone" (joyco): same drag state, single-file display, remove button and
// error line, rewritten without shadcn dependencies and restyled for this portal.
const ACCEPT = [".pdf", ".docx", ".txt"];
const MAX_MB = 10;

export default function Dropzone({ file, onFile }: { file: File | null; onFile: (f: File | null) => void }) {
  const input = useRef<HTMLInputElement>(null);
  const [dragging, setDragging] = useState(false);
  const [error, setError] = useState<string | null>(null);

  function take(f: File | undefined) {
    if (!f) return;
    const ext = f.name.slice(f.name.lastIndexOf(".")).toLowerCase();
    if (!ACCEPT.includes(ext)) { setError(`${f.name} is not a PDF, Word (.docx) or text file.`); return; }
    if (f.size > MAX_MB * 1024 * 1024) { setError(`${f.name} is larger than ${MAX_MB} MB.`); return; }
    setError(null);
    onFile(f);
  }
  const stop = (e: DragEvent) => { e.preventDefault(); e.stopPropagation(); };
  const size = (b: number) => (b < 1024 * 1024 ? `${Math.max(1, Math.round(b / 1024))} KB` : `${(b / 1024 / 1024).toFixed(1)} MB`);

  return (
    <div className="grid gap-2">
      <div
        data-dragging={dragging || undefined}
        onDragEnter={e => { stop(e); setDragging(true); }}
        onDragOver={stop}
        onDragLeave={e => { stop(e); setDragging(false); }}
        onDrop={e => { stop(e); setDragging(false); take(e.dataTransfer.files?.[0]); }}
        className="relative flex min-h-64 flex-col items-center justify-center rounded-[22px] border-2 border-dashed border-brand/30 bg-[radial-gradient(70%_60%_at_50%_0%,rgba(59,91,255,0.08),transparent_70%)] p-10 text-center transition-colors duration-200 hover:border-brand/60 data-[dragging=true]:border-brand data-[dragging=true]:bg-brand-soft has-[input:focus-visible]:outline has-[input:focus-visible]:outline-3 has-[input:focus-visible]:outline-[#2A6FDB]"
      >
        <input ref={input} type="file" accept={ACCEPT.join(",")} className="sr-only" aria-label="Choose your assignment file"
               onChange={e => { take(e.target.files?.[0]); e.target.value = ""; }} />
        {file ? (
          <div className="flex items-center gap-4 rounded-2xl border border-rule bg-paper p-4 text-left shadow-sm">
            <span className="grid size-12 place-items-center rounded-xl bg-brand-soft text-brand"><FileText aria-hidden className="size-6" strokeWidth={1.8} /></span>
            <div>
              <p className="font-bold">{file.name}</p>
              <p className="text-sm text-muted">{size(file.size)}</p>
            </div>
            <button type="button" onClick={() => onFile(null)} aria-label={`Remove ${file.name}`}
                    className="ml-4 rounded-full p-2 text-muted hover:bg-desk hover:text-pen"><X aria-hidden className="size-5" /></button>
          </div>
        ) : (
          <>
            <span className="mb-4 grid size-16 place-items-center rounded-2xl bg-paper text-brand shadow-[0_10px_30px_-12px_rgba(59,91,255,0.5)]"><Upload aria-hidden className="size-7" strokeWidth={1.8} /></span>
            <p className="text-lg font-bold">Drop your assignment here</p>
            <p className="mb-4 text-sm text-muted">PDF, Word (.docx) or text, up to {MAX_MB} MB. Scanned images can't be read.</p>
            <button type="button" className="press glow rounded-full bg-brand px-6 py-2.5 font-semibold text-paper hover:bg-brand-deep" onClick={() => input.current?.click()}>Choose a file</button>
          </>
        )}
      </div>
      {error && <p role="alert" className="text-sm text-pen">{error}</p>}
    </div>
  );
}
