import { useState } from "react";
import { ServerCrash, ServerCog } from "lucide-react";
import { api } from "../api/client";
import { usePolling } from "../api/usePolling";
import { Alert, PageHeader, Panel, btnPrimary, btnSecondary } from "../components/ui";

export default function SystemPage() {
  const { data, error, refresh } = usePolling(api.status, 5000);
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState<string | null>(null);
  const down = data?.analysisService === "DOWN";
  async function set(v: boolean) {
    setBusy(true); setErr(null);
    try { await api.setOutage(v); await refresh(); } catch (e) { setErr((e as Error).message); } finally { setBusy(false); }
  }
  return (
    <div className="max-w-3xl">
      <PageHeader title="Checking service" intro="Use this to show what happens when automatic checking fails. While it is down, new submissions skip the comparison and go to a faculty member as a manual verification task." />
      {(error || err) && <div className="mb-4"><Alert>{error || err}</Alert></div>}
      {data && (
        <Panel>
          <div className="flex flex-wrap items-center gap-5">
            <span className={`grid size-14 place-items-center rounded-2xl ${down ? "bg-[#FDF6EA] text-warn" : "bg-[#EFF8F2] text-ok"}`}>{down ? <ServerCrash className="size-7" /> : <ServerCog className="size-7" />}</span>
            <div className="flex-1">
              <p className="text-xl font-semibold">{down ? "Automatic checking is down" : "Automatic checking is online"}</p>
              <p className="text-sm text-muted">Last changed by {data.changedBy}, {new Date(data.changedAt).toLocaleString()}</p>
            </div>
            {down
              ? <button className={btnPrimary} disabled={busy} onClick={() => set(false)}>Bring checking back online</button>
              : <button className={btnSecondary} disabled={busy} onClick={() => set(true)}>Simulate an outage</button>}
          </div>
          <ol className="mt-6 grid gap-2 border-t border-rule pt-5 text-sm text-muted">
            <li>1. A student submits while checking is down.</li>
            <li>2. The parse-text worker raises the BPMN error ANALYSIS_UNAVAILABLE.</li>
            <li>3. The main process catches it on “Analyze Document” and opens “Manual verification” in the Faculty lane.</li>
            <li>4. Faculty enter the scores in their review queue; the same DMN rules then decide the route.</li>
          </ol>
        </Panel>
      )}
    </div>
  );
}
