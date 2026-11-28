import { useState } from "react";
import { Plus, X } from "lucide-react";
import { inputCls } from "./ui";

export type Ref = { id: string; value: string };
let counter = 0;
const newRef = (): Ref => ({ id: `ref-${++counter}`, value: "" });

/** Dynamic list of the sources the student declares (added/removed at runtime, sent as an array). */
export default function ReferenceBuilder({ onChange }: { onChange: (refs: string[]) => void }) {
  const [refs, setRefs] = useState<Ref[]>([newRef()]);
  function update(next: Ref[]) {
    setRefs(next);
    onChange(next.map(r => r.value.trim()).filter(Boolean));
  }
  return (
    <fieldset className="grid gap-2">
      <legend className="mb-1 text-sm font-semibold">Sources you used</legend>
      {refs.map((r, i) => (
        <div key={r.id} className="flex gap-2">
          <input aria-label={`Reference ${i + 1}`} className={inputCls} value={r.value}
                 placeholder="Sharma, R. (2021). Food waste in campus canteens."
                 onChange={e => update(refs.map(x => x.id === r.id ? { ...x, value: e.target.value } : x))} />
          <button type="button" aria-label={`Remove reference ${i + 1}`} disabled={refs.length === 1}
                  className="rounded-lg px-2 text-muted hover:bg-desk hover:text-pen disabled:opacity-30" onClick={() => update(refs.filter(x => x.id !== r.id))}>
            <X aria-hidden className="size-5" />
          </button>
        </div>
      ))}
      <div>
        <button type="button" className="inline-flex items-center gap-1.5 py-1 font-semibold text-brand hover:underline" onClick={() => update([...refs, newRef()])}>
          <Plus aria-hidden className="size-4" />Add reference
        </button>
      </div>
    </fieldset>
  );
}
