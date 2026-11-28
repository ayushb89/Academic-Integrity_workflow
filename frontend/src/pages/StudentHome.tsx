import { Link } from "react-router-dom";
import { FileUp, MessageCircleQuestion } from "lucide-react";
import { api } from "../api/client";
import { usePolling } from "../api/usePolling";
import { useAuth } from "../auth";
import { Alert, Badge, Empty, PageHeader, Panel, btnPrimary } from "../components/ui";

export default function StudentHome() {
  const { user } = useAuth();
  const cases = usePolling(api.cases, 5000);
  const tasks = usePolling(api.tasks, 5000);
  const msgs = usePolling(api.notifications, 8000);
  const first = user?.displayName.split(" ")[0];
  const open = (cases.data ?? []).filter(c => !["RECORDED", "CLOSED", "REJECTED"].includes(c.status)).length;
  const questions = tasks.data?.length ?? 0;

  return (
    <div>
      <PageHeader title={`Hello, ${first}`} intro={`Register number ${user?.studentId}. Your submissions and any questions from reviewers are below.`}
        actions={<Link to="/app/submit" className={btnPrimary}><FileUp className="size-4" />Submit an assignment</Link>} />

      {questions > 0 && (
        <div className="mb-6"><Alert kind="warn"><b>A reviewer has a question for you.</b> <Link to="/app/inbox" className="font-semibold underline">Answer it now</Link>. If nobody answers in time (2 minutes in this demo), the reviewer decides without your answer.</Alert></div>
      )}

      <div className="mb-8 grid gap-4 sm:grid-cols-3">
        {[["Submissions", cases.data?.length ?? "–"], ["Still in progress", cases.data ? open : "–"], ["Questions waiting", tasks.data ? questions : "–"]].map(([l, v]) => (
          <div key={l as string} className="card card-hover px-5 py-4">
            <p className="text-sm text-muted">{l}</p>
            <p className="tnum mt-1 font-display text-3xl font-semibold">{v}</p>
          </div>
        ))}
      </div>

      <Panel title="Recent submissions" aside={<Link to="/app/cases" className="text-sm font-semibold text-brand hover:underline">See all</Link>} pad={false}>
        {cases.error && <div className="p-5"><Alert>{cases.error}</Alert></div>}
        {cases.data && cases.data.length === 0 && <div className="p-5"><Empty title="Nothing submitted yet">Upload your first assignment to see how it is checked.</Empty></div>}
        <ul className="divide-y divide-rule">
          {(cases.data ?? []).slice(0, 5).map(c => (
            <li key={c.id}>
              <Link to={`/app/cases/${c.id}`} className="lift flex flex-wrap items-center gap-x-6 gap-y-1 px-5 py-4 hover:bg-desk/60">
                <span className="min-w-0 flex-1"><span className="block truncate font-semibold">{c.fileName}</span><span className="text-sm text-muted">{c.courseCode}, case {c.id}</span></span>
                <Badge value={c.status} />
                <span className="w-24 text-right text-sm text-muted">{new Date(c.createdAt).toLocaleDateString()}</span>
              </Link>
            </li>
          ))}
        </ul>
      </Panel>

      <Panel title="Latest messages" aside={<Link to="/app/messages" className="text-sm font-semibold text-brand hover:underline">All messages</Link>} className="mt-6" pad={false}>
        {msgs.data && msgs.data.length === 0 && <p className="p-5 text-sm text-muted">No messages yet. You will be told here when a decision is made about your work.</p>}
        <ul className="divide-y divide-rule">{(msgs.data ?? []).slice(0, 3).map(n => (
          <li key={n.id} className="px-5 py-3.5"><p className="font-semibold">{n.subject}</p><p className="text-sm text-muted">{n.body}</p><p className="mt-0.5 text-xs text-muted">{new Date(n.createdAt).toLocaleString()}</p></li>
        ))}</ul>
      </Panel>

      <div className="mt-6 flex items-start gap-3 card p-5 text-sm text-muted">
        <MessageCircleQuestion aria-hidden className="mt-0.5 size-5 shrink-0 text-brand" />
        <p>Quoting with a citation is fine: quoted text and your reference list are never counted as copying. If a reviewer is unsure, they will ask you before deciding.</p>
      </div>
    </div>
  );
}
