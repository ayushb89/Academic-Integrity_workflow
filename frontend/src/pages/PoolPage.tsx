import { BookOpen, Users } from "lucide-react";
import { api } from "../api/client";
import { usePolling } from "../api/usePolling";
import { Alert, Chip, PageHeader } from "../components/ui";

const PEER = /^Peer submission (DOC-\w+) \(([^,]+), (.+)\)$/;

export default function PoolPage() {
  const { data, error } = usePolling(api.pool, 10000);
  const lib = data?.sources.filter(s => s.kind !== "PEER") ?? [];
  const peer = data?.sources.filter(s => s.kind === "PEER") ?? [];
  return (
    <div>
      <PageHeader title="Reference library" intro={data ? <>Every submission is compared with these {data.count} documents. A student's own earlier work is left out. To add reading, put a PDF, Word or text file in <code className="rounded-md bg-desk px-1.5 py-0.5 text-sm text-ink">{data.libraryFolder}</code>.</> : undefined} />
      {error && <Alert>{error}</Alert>}
      {data && (
        <div className="grid gap-6">
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="card card-hover flex items-start gap-4 p-5"><Chip><BookOpen className="size-5" aria-hidden /></Chip><div><p className="tnum text-2xl font-bold">{lib.length}</p><p className="font-semibold">Reading list</p><p className="text-sm text-muted">Course material from the library folder</p></div></div>
            <div className="card card-hover flex items-start gap-4 p-5"><Chip tone="warn"><Users className="size-5" aria-hidden /></Chip><div><p className="tnum text-2xl font-bold">{peer.length}</p><p className="font-semibold">Other students' submissions</p><p className="text-sm text-muted">Every earlier assignment, so copying between students is caught</p></div></div>
          </div>
          <div className="overflow-x-auto card">
            <table className="w-full text-left text-[0.9375rem]">
              <thead className="border-b border-rule bg-desk/60 text-sm text-muted"><tr><th className="px-5 py-3 font-medium">Document</th><th className="px-5 py-3 font-medium">Kind</th><th className="px-5 py-3 text-right font-medium">Words</th></tr></thead>
              <tbody className="divide-y divide-rule">{data.sources.map(s => {
                const isPeer = s.kind === "PEER";
                const m = s.name.match(PEER);
                return (
                  <tr key={s.name} className="transition-colors duration-150 hover:bg-brand-soft/40">
                    <td className="px-5 py-3"><div className="flex items-center gap-3">
                      <span className={`grid size-9 shrink-0 place-items-center rounded-xl ${isPeer ? "bg-[#FDF3E3] text-warn" : "bg-brand-soft text-brand"}`}>{isPeer ? <Users className="size-4" aria-hidden /> : <BookOpen className="size-4" aria-hidden />}</span>
                      <span className="min-w-0"><span className="block truncate font-medium">{m ? m[3] : s.name}</span>{m && <span className="block text-sm text-muted">{m[1]}, student {m[2]}</span>}</span>
                    </div></td>
                    <td className="px-5 py-3"><span className={`inline-flex rounded-full px-2.5 py-0.5 text-[0.8125rem] font-semibold ${isPeer ? "bg-[#FDF3E3] text-warn" : "bg-brand-soft text-brand"}`}>{isPeer ? "Student submission" : "Reading list"}</span></td>
                    <td className="tnum px-5 py-3 text-right">{s.words}</td>
                  </tr>
                );
              })}</tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
