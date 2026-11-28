import { Link } from "react-router-dom";
import { History as HistoryIcon } from "lucide-react";
import { api } from "../api/client";
import { usePolling } from "../api/usePolling";
import { Badge, Panel } from "./ui";

const COUNTED: Record<string, string> = { CONFIRMED: "Counts: confirmed", OPEN_HIGH: "Counts: high, undecided", CLEARED_HIGH: "Not counted: cleared", NONE: "" };

/** Reviewer-only panel: the student's earlier submissions and how many count as earlier offences in the DMN. */
export default function StudentHistory({ studentId, exclude }: { studentId: string; exclude?: string }) {
  const { data } = usePolling(() => api.history(studentId, exclude), 15000, [studentId, exclude]);
  if (!data) return null;
  const repeat = data.priorOffences > 0;
  return (
    <Panel title="Student history" aside={<span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-[0.8125rem] font-semibold ${repeat ? "bg-[#FBE5E3] text-pen" : "bg-[#E4F2EA] text-ok"}`}><HistoryIcon className="size-3.5" />{repeat ? `${data.priorOffences} earlier offence${data.priorOffences > 1 ? "s" : ""}` : "No earlier offences"}</span>}>
      <p className="text-sm text-muted">
        {data.studentId}: {data.submissions} earlier submission{data.submissions === 1 ? "" : "s"}. Counted for the decision rules: {data.confirmed} confirmed (warning or penalty)
        {data.openHigh > 0 && `, ${data.openHigh} high-priority still undecided`}{data.recordedBefore > 0 && `, ${data.recordedBefore} recorded before this system`}.
        {data.clearedHigh > 0 && ` ${data.clearedHigh} earlier high-priority case${data.clearedHigh > 1 ? "s were" : " was"} cleared by people and is not counted.`}
        {" "}With 1 earlier offence the case is at least Medium and goes to the board unless faculty dismiss it; with 2 or more it is High.
      </p>
      {data.cases.length > 0 && (
        <ul className="mt-4 divide-y divide-rule rounded-lg border border-rule text-sm">
          {data.cases.map(c => (
            <li key={c.id} className="flex flex-wrap items-center gap-x-4 gap-y-1 px-4 py-2.5">
              <Link to={`/app/cases/${c.id}`} className="min-w-0 flex-1 truncate font-semibold text-ink hover:text-brand hover:underline">{c.fileName}</Link>
              <span className="text-muted">{new Date(c.createdAt).toLocaleDateString()}</span>
              <Badge value={c.riskLevel} />
              <Badge value={c.finalOutcome ?? c.status} />
              {COUNTED[c.counted] && <span className={`text-[0.8125rem] font-semibold ${c.counted === "CLEARED_HIGH" ? "text-muted" : "text-pen"}`}>{COUNTED[c.counted]}</span>}
            </li>
          ))}
        </ul>
      )}
    </Panel>
  );
}
