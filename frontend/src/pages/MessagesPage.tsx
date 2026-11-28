import { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { AlarmClock, ArrowUpRight, Bell, CheckCircle2, Inbox, MailOpen, Search, ShieldAlert, XCircle } from "lucide-react";
import { api, type NotificationRow } from "../api/client";
import { usePolling } from "../api/usePolling";
import { useAuth } from "../auth";
import { Alert, PageHeader, inputCls } from "../components/ui";

const INTRO: Record<string, [string, string]> = {
  STUDENT: ["Messages", "Decisions and notices about your submissions. A copy is also e-mailed to you."],
  FACULTY: ["Reminders", "Reminders the workflow sends when a faculty review has waited too long."],
  BOARD: ["Escalations", "Alerts sent when a board decision passes its deadline."],
};

/** Picks an icon and colour from what the notice is about. */
function kind(n: NotificationRow) {
  const t = `${n.subject} ${n.body}`.toLowerCase();
  if (t.includes("penalty") || t.includes("sla") || t.includes("escalat")) return { Icon: ShieldAlert, cls: "bg-[#FDECEC] text-pen", label: "Action needed" };
  if (t.includes("could not be accepted") || t.includes("rejected")) return { Icon: XCircle, cls: "bg-desk text-muted", label: "Not accepted" };
  if (t.includes("reminder")) return { Icon: AlarmClock, cls: "bg-[#FDF3E3] text-warn", label: "Reminder" };
  if (t.includes("warning")) return { Icon: Bell, cls: "bg-[#FDF3E3] text-warn", label: "Warning" };
  if (t.includes("cleared") || t.includes("no_action") || t.includes("overturned")) return { Icon: CheckCircle2, cls: "bg-[#E8F6EE] text-ok", label: "Cleared" };
  return { Icon: Bell, cls: "bg-brand-soft text-brand", label: "Notice" };
}
const when = (d: string) => {
  const t = new Date(d); const today = new Date();
  return t.toDateString() === today.toDateString() ? t.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" }) : t.toLocaleDateString([], { day: "numeric", month: "short" });
};
/** Notice bodies carry a portal link at the end; show it as a button instead of a raw URL. */
const clean = (b: string) => b.replace(/Open Integrity Desk to see the details:?\s*\S*/i, "").trim();

export default function MessagesPage() {
  const { user } = useAuth();
  const { data, error } = usePolling(api.notifications, 6000);
  const [title, intro] = INTRO[user?.role ?? "STUDENT"];
  const [q, setQ] = useState("");
  const [sel, setSel] = useState<string | null>(null);
  const rows = useMemo(() => (data ?? []).filter(n => `${n.subject} ${n.body} ${n.recipient}`.toLowerCase().includes(q.toLowerCase())), [data, q]);
  useEffect(() => { if (!sel && rows.length) setSel(rows[0].id); }, [rows, sel]);
  const open = rows.find(n => n.id === sel) ?? null;

  return (
    <div>
      <PageHeader title={title} intro={intro} />
      {error && <Alert>{error}</Alert>}
      <div className="card grid overflow-hidden lg:h-[calc(100dvh-15rem)] lg:min-h-[32rem] lg:grid-cols-[22rem_minmax(0,1fr)]">
        <div className="flex min-h-0 flex-col border-b border-rule lg:border-b-0 lg:border-r">
          <div className="border-b border-rule p-3">
            <div className="relative">
              <Search aria-hidden className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted" />
              <input aria-label="Search messages" placeholder="Search messages" className={`${inputCls} pl-9`} value={q} onChange={e => setQ(e.target.value)} />
            </div>
          </div>
          <ul className="min-h-0 flex-1 divide-y divide-rule overflow-y-auto">
            {data && rows.length === 0 && <li className="p-8 text-center text-sm text-muted">No messages{q ? " match this search" : " yet"}.</li>}
            {rows.map(n => {
              const k = kind(n);
              return (
                <li key={n.id}>
                  <button onClick={() => setSel(n.id)} aria-current={n.id === sel}
                    className={`flex w-full gap-3 px-4 py-3.5 text-left transition-colors duration-150 ${n.id === sel ? "bg-brand-soft" : "hover:bg-desk"}`}>
                    <span className={`grid size-9 shrink-0 place-items-center rounded-xl ${k.cls}`}><k.Icon className="size-4" aria-hidden /></span>
                    <span className="min-w-0 flex-1">
                      <span className="flex items-baseline gap-2"><span className={`truncate font-semibold ${n.id === sel ? "text-brand" : ""}`}>{n.subject}</span><span className="ml-auto shrink-0 text-xs text-muted">{when(n.createdAt)}</span></span>
                      <span className="block truncate text-sm text-muted">{clean(n.body)}</span>
                    </span>
                  </button>
                </li>
              );
            })}
          </ul>
        </div>

        <div className="min-h-0 overflow-y-auto bg-desk/40 p-4 md:p-8">
          {!open && (
            <div className="grid h-full place-items-center text-center">
              <div><span className="mx-auto grid size-14 place-items-center rounded-2xl bg-brand-soft text-brand"><Inbox className="size-7" aria-hidden /></span><p className="mt-3 font-semibold">No message selected</p></div>
            </div>
          )}
          {open && (() => {
            const k = kind(open);
            return (
              <article className="mx-auto max-w-2xl overflow-hidden rounded-[20px] border border-rule bg-paper shadow-sm">
                <header className="flex items-center gap-3 border-b border-rule px-6 py-4">
                  <span className="grid size-10 place-items-center rounded-full bg-brand text-sm font-bold text-paper">ID</span>
                  <div className="min-w-0 flex-1">
                    <p className="font-semibold">Integrity Desk</p>
                    <p className="truncate text-sm text-muted">to {open.recipient}, via {open.channel.toLowerCase()} and e-mail</p>
                  </div>
                  <span className="text-sm text-muted">{new Date(open.createdAt).toLocaleString()}</span>
                </header>
                <div className="px-6 py-7">
                  <span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-[0.8125rem] font-semibold ${k.cls}`}><k.Icon className="size-3.5" aria-hidden />{k.label}</span>
                  <h2 className="mt-3 text-2xl font-bold tracking-tight">{open.subject}</h2>
                  <div className="mt-4 grid gap-3 text-[0.9375rem] leading-relaxed">{clean(open.body).split(/\n+/).map((p, i) => <p key={i}>{p}</p>)}</div>
                  {open.caseId && (
                    <Link to={`/app/cases/${open.caseId}`} className="press group mt-7 inline-flex items-center gap-2 rounded-full bg-ink px-5 py-2.5 font-semibold text-paper hover:bg-[#1F2937]">
                      Open case {open.caseId}<ArrowUpRight className="size-4 transition-transform duration-200 group-hover:-translate-y-0.5 group-hover:translate-x-0.5" aria-hidden />
                    </Link>
                  )}
                </div>
                <footer className="flex items-center gap-2 border-t border-rule px-6 py-4 text-xs text-muted"><MailOpen className="size-3.5" aria-hidden />Sent automatically by the integrity workflow. Every decision is made by a person, and students can appeal.</footer>
              </article>
            );
          })()}
        </div>
      </div>
    </div>
  );
}
