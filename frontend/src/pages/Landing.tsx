import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { ArrowRight, Timer, ClipboardCheck, FileUp, Gavel, GraduationCap, ScanSearch, Scale, ServerCrash, UserRoundCheck } from "lucide-react";
import { api, type SystemStatus } from "../api/client";
import { useAuth, HOME } from "../auth";
import { Logo, LogoMark } from "../components/Logo";
import { Words, btnPrimary, btnSecondary } from "../components/ui";

function StatusChip() {
  const [s, setS] = useState<SystemStatus | null>(null);
  useEffect(() => { api.status().then(setS).catch(() => setS(null)); }, []);
  if (!s) return null;
  const up = s.analysisService === "UP";
  return (
    <p className="inline-flex items-center gap-2 rounded-full border border-rule bg-paper/80 px-3.5 py-1.5 text-sm font-medium text-muted shadow-sm backdrop-blur">
      <span aria-hidden className={`size-2 rounded-full ${up ? "bg-ok" : "bg-warn"}`} />
      {up ? "Automatic checking is online" : "Automatic checking is down: faculty are checking by hand"}
    </p>
  );
}

/** Soft blue silk wave behind the hero (no grid): two blurred ribbons. */
function Silk() {
  return (
    <div aria-hidden className="pointer-events-none absolute inset-0 -z-10">
      <div className="absolute inset-0 bg-[linear-gradient(180deg,#FFFFFF_0%,#F4F6FF_55%,#FFFFFF_100%)]" />
      <svg className="absolute bottom-[-10%] left-1/2 h-[75%] w-[160%] -translate-x-1/2 blur-2xl" viewBox="0 0 1600 600" preserveAspectRatio="none">
        <defs>
          <linearGradient id="silkA" x1="0" x2="1"><stop offset="0" stopColor="#3B5BFF" stopOpacity="0.05" /><stop offset="0.5" stopColor="#3B5BFF" stopOpacity="0.32" /><stop offset="1" stopColor="#6E8BFF" stopOpacity="0.12" /></linearGradient>
          <linearGradient id="silkB" x1="1" x2="0"><stop offset="0" stopColor="#3B5BFF" stopOpacity="0.28" /><stop offset="0.6" stopColor="#A5B4FF" stopOpacity="0.18" /><stop offset="1" stopColor="#FFFFFF" stopOpacity="0" /></linearGradient>
        </defs>
        <path d="M0 380 C 300 250, 520 520, 820 400 S 1350 200, 1600 330 L1600 600 L0 600Z" fill="url(#silkA)" />
        <path d="M0 470 C 360 360, 640 600, 980 470 S 1420 330, 1600 420 L1600 600 L0 600Z" fill="url(#silkB)" />
      </svg>
    </div>
  );
}

/** The hero visual: what a reviewer actually sees for one submission. */
function ReportPreview() {
  const meters: [string, number, string][] = [["Copied word for word", 34, "bg-mark"], ["Reworded from a source", 18, "bg-rew"]];
  return (
    <div className="rise rise-4 relative overflow-hidden rounded-[22px] border border-rule bg-paper text-ink shadow-[0_40px_90px_-30px_rgba(59,91,255,0.35)]">
      <div className="flex items-center justify-between gap-3 border-b border-rule px-5 py-3">
        <div className="flex items-center gap-2.5 text-sm">
          <span aria-hidden className="flex gap-1.5"><i className="size-2.5 rounded-full bg-rule" /><i className="size-2.5 rounded-full bg-rule" /><i className="size-2.5 rounded-full bg-rule" /></span>
          <span className="font-semibold">climate-policy-essay.docx</span>
        </div>
        <span className="rounded-full bg-[#FBE5E3] px-2.5 py-0.5 text-[0.8125rem] font-semibold text-pen">High priority</span>
      </div>
      <div className="grid md:grid-cols-[1fr_13.5rem]">
        <p className="script p-5 text-[0.95rem] leading-[1.8] md:p-6">
          Coastal cities are already adapting to rising seas.{" "}
          <mark className="hl-copied hl-uncited sweep">Sea levels have risen by about twenty centimetres since 1900 and the rate is accelerating</mark>
          , which puts low-lying neighbourhoods at risk.{" "}
          <mark className="hl-reworded sweep sweep-2">Warmer oceans expand, and melting land ice adds even more water to them</mark>
          . As one report puts it,{" "}
          <mark className="hl-excluded">“adaptation is cheaper than recovery”</mark> (IPCC, 2022).
        </p>
        <div className="grid content-start gap-4 border-t border-rule bg-desk/60 p-5 text-sm md:border-l md:border-t-0">
          {meters.map(([l, v, c], i) => (
            <div key={l}>
              <div className="flex justify-between"><span className="text-muted">{l}</span><b className="tnum">{v}%</b></div>
              <div className="mt-1.5 h-1.5 rounded-full bg-rule"><div className={`grow h-full rounded-full ${c}`} style={{ width: `${v * 2}%`, animationDelay: `${900 + i * 200}ms` }} /></div>
            </div>
          ))}
          <div className="flex justify-between"><span className="text-muted">Missing citations</span><b className="tnum text-pen">2</b></div>
          <div className="rounded-lg border border-rule bg-paper p-3">
            <p className="text-muted">Sent to</p>
            <p className="font-semibold">Integrity board</p>
            <p className="mt-0.5 text-[0.8125rem] text-muted">by the DMN rule “copied ≥ 20%”</p>
          </div>
        </div>
      </div>
    </div>
  );
}

const STEPS = [
  { icon: FileUp, title: "Student uploads", text: "PDF, Word or text, up to 10 MB. Quotations and the reference list are set aside, because quoting with a citation is allowed." },
  { icon: ScanSearch, title: "The text is compared", text: "Every five-word stretch is matched against the reading list and other students' work. Reworded sentences are caught by meaning, not exact words." },
  { icon: Scale, title: "Rules set a priority", text: "Camunda DMN tables turn the evidence into Low, Medium or High. Low is cleared automatically; the rest go to people." },
  { icon: UserRoundCheck, title: "A person decides", text: "Faculty or the integrity board read the highlighted passages, can ask the student a question, and record the outcome. Students can appeal." },
];

const ROLES = [
  { icon: GraduationCap, name: "Students", points: ["Upload an assignment and see the result of the check", "Answer a reviewer's question from the portal", "Follow the case and appeal a warning or penalty"] },
  { icon: ClipboardCheck, name: "Faculty", points: ["Review medium-priority cases with every match highlighted", "Check submissions by hand when automatic checking is down", "Clear, ask for clarification, or escalate"] },
  { icon: Gavel, name: "Integrity board", points: ["Judge each evidence item for high-priority cases", "Record no action, a warning or a penalty", "Decide appeals; the dean is alerted if a decision is late"] },
];

export default function Landing() {
  const { user } = useAuth();
  const go = (id: string) => document.getElementById(id)?.scrollIntoView({ behavior: "smooth", block: "start" });
  const gold = "press group inline-flex items-center justify-center gap-2 rounded-full bg-ink px-5 py-2.5 font-semibold text-paper shadow-[0_10px_24px_-10px_rgba(11,18,32,0.6)] hover:bg-[#1F2937]";
  const primary = user ? <Link to={HOME[user.role]} className={gold}>Open your portal<ArrowRight className="size-4 transition-transform duration-200 group-hover:translate-x-0.5" aria-hidden /></Link> : <Link to="/login" className={gold}>Sign in<ArrowRight className="size-4 transition-transform duration-200 group-hover:translate-x-0.5" aria-hidden /></Link>;
  const primaryLight = user ? <Link to={HOME[user.role]} className={btnPrimary}>Open your portal</Link> : <Link to="/login" className={btnPrimary}>Sign in</Link>;

  return (
    <div className="overflow-x-clip bg-paper">
      <header className="fixed inset-x-0 top-4 z-40 px-4">
        <div className="mx-auto flex max-w-5xl items-center gap-4 rounded-full border border-rule/80 bg-paper/85 py-2 pl-5 pr-2 shadow-[0_8px_30px_-12px_rgba(11,18,32,0.18)] backdrop-blur-md">
          <Logo />
          <nav aria-label="Sections" className="mx-auto hidden gap-1 text-[0.9375rem] md:flex">
            {[["how", "How it works"], ["roles", "Who uses it"], ["report", "The report"], ["fallback", "Fallback"]].map(([id, l]) => (
              <button key={id} onClick={() => go(id)} className="press rounded-full px-3.5 py-1.5 font-medium text-muted hover:bg-desk hover:text-ink">{l}</button>
            ))}
          </nav>
          <div className="ml-auto flex items-center gap-1.5 md:ml-0">
            {!user && <Link to="/register" className="press hidden rounded-full px-4 py-2 font-semibold text-ink hover:bg-desk sm:inline-block">Create account</Link>}
            {primary}
          </div>
        </div>
      </header>

      <main>
        <section className="relative isolate overflow-hidden pb-24 pt-40 md:pt-48">
          <Silk />
          <div className="relative mx-auto max-w-4xl px-5 text-center">
            <div className="rise flex justify-center"><StatusChip /></div>
            <h1 className="rise rise-2 mx-auto mt-7 max-w-3xl text-[2.6rem] font-bold leading-[1.06] tracking-[-0.04em] md:text-[4rem]">
              Every assignment checked.<br /><Words text="Every decision human." base={450} className="text-brand" />
            </h1>
            <p className="rise rise-3 mx-auto mt-6 max-w-xl text-lg text-muted">Plagiarism review for universities, run as a Camunda workflow from upload to decision.</p>
            <div className="rise rise-4 mt-9 flex flex-wrap justify-center gap-3">
              {primary}
              {!user && <Link to="/register" className={btnSecondary}>Create a student account</Link>}
            </div>
          </div>
          <div className="relative mx-auto mt-16 max-w-4xl px-5"><ReportPreview /></div>
        </section>

        <section className="mx-auto max-w-6xl px-5 pb-8">
          <ul className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            {[[ScanSearch, "28 of 28", "copies caught on essays it had never seen"], [UserRoundCheck, "0 of 30", "honest essays wrongly flagged"], [Scale, "6 DMN tables", "make every routing decision"], [Gavel, "3 roles", "student, faculty and integrity board"]].map(([I, a, b]) => {
              const Icon = I as typeof Gavel;
              return (
                <li key={a as string} className="card card-hover flex items-start gap-3.5 p-5">
                  <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-brand-soft text-brand"><Icon className="size-5" aria-hidden /></span>
                  <span><span className="tnum block text-xl font-bold tracking-tight">{a as string}</span><span className="mt-0.5 block text-sm text-muted">{b as string}</span></span>
                </li>
              );
            })}
          </ul>
        </section>

        <section id="how" className="scroll-mt-24">
          <div className="mx-auto max-w-6xl px-5 py-20">
            <h2 className="max-w-2xl text-3xl font-semibold md:text-4xl">How a submission moves</h2>
            <p className="mt-3 max-w-2xl text-muted">The same four steps for every assignment. The scores only tell reviewers where to look.</p>
            <ol className="mt-12 grid gap-10 md:grid-cols-4 md:gap-6">
              {STEPS.map(({ icon: Icon, title, text }, i) => (
                <li key={title} className="relative rounded-2xl p-3 transition-colors duration-200 hover:bg-brand-soft/50">
                  {i < STEPS.length - 1 && <span aria-hidden className="absolute left-12 right-0 top-5 hidden h-px bg-rule md:block" />}
                  <span className="relative grid size-10 place-items-center rounded-full bg-brand text-paper"><Icon className="size-5" aria-hidden /></span>
                  <p className="mt-4 text-sm font-semibold text-brand">Step {i + 1}</p>
                  <h3 className="mt-1 text-lg font-semibold">{title}</h3>
                  <p className="mt-2 text-[0.9375rem] text-muted">{text}</p>
                </li>
              ))}
            </ol>
          </div>
        </section>

        <section id="fallback" className="scroll-mt-20 mx-auto max-w-6xl px-5 py-20">
          <div className="grid items-center gap-10 rounded-[28px] bg-desk p-8 md:grid-cols-[auto_1fr_1fr] md:p-12">
            <span className="grid size-16 place-items-center rounded-2xl bg-paper text-brand shadow-sm"><ServerCrash aria-hidden className="size-8" strokeWidth={1.6} /></span>
            <div>
              <h2 className="text-2xl font-bold md:text-[1.75rem]">If automatic checking is down, a teacher checks it.</h2>
              <p className="mt-3 text-muted">Submissions are never lost or blocked. The workflow catches the failure and opens a manual verification task.</p>
            </div>
            <ol className="grid gap-3 text-[0.9375rem]">
              {["The student uploads as usual", "The comparison service fails and raises ANALYSIS_UNAVAILABLE", "The workflow catches it and opens “Manual verification” for faculty", "Faculty enter the scores; the same DMN rules decide what happens next"].map((t, i) => (
                <li key={t} className="flex gap-3"><span className="grid size-6 shrink-0 place-items-center rounded-full bg-brand text-sm font-bold text-paper">{i + 1}</span><span>{t}</span></li>
              ))}
            </ol>
          </div>
        </section>

        <section className="mx-auto max-w-6xl px-5 pb-20">
          <div className="grid gap-4 md:grid-cols-[1.4fr_1fr]">
            <figure className="tile relative min-h-[22rem] overflow-hidden rounded-[28px] bg-brand-soft">
              <img src="https://images.unsplash.com/photo-1501503069356-3c6b82a17d89?auto=format&fit=crop&w=1400&q=70" alt="Students working at tables in a university library" loading="lazy" className="absolute inset-0 size-full object-cover" />
              <figcaption className="absolute inset-x-4 bottom-4 rounded-2xl bg-white/90 p-4 shadow-sm backdrop-blur-md md:inset-x-auto md:max-w-sm">
                <p className="font-semibold">Built for a real department</p>
                <p className="mt-0.5 text-sm text-muted">Hundreds of submissions a term, checked the same way every time, with each step recorded in Camunda.</p>
              </figcaption>
            </figure>
            <div className="grid gap-4">
              <figure className="tile relative min-h-[10.5rem] overflow-hidden rounded-[28px] bg-brand-soft">
                <img src="https://images.unsplash.com/photo-1506377872008-6645d9d29ef7?auto=format&fit=crop&w=900&q=70" alt="A student taking a book from a library shelf" loading="lazy" className="absolute inset-0 size-full object-cover" />
              </figure>
              <div className="tile card flex items-start gap-4 p-6">
                <span className="grid size-12 shrink-0 place-items-center rounded-2xl bg-brand-soft text-brand"><Timer className="size-6" aria-hidden /></span>
                <div>
                  <p className="text-sm font-semibold text-brand">From upload to reviewer</p>
                  <p className="mt-1 text-[1.75rem] font-bold leading-tight tracking-tight">Under a minute</p>
                  <p className="mt-1 text-sm text-muted">The case arrives already routed, with every match highlighted and its source attached.</p>
                </div>
              </div>
            </div>
          </div>
        </section>

        <section id="roles" className="scroll-mt-20 mx-auto max-w-6xl px-5 pb-20">
          <h2 className="text-3xl font-semibold md:text-4xl">One case, three kinds of people</h2>
          <p className="mt-3 max-w-2xl text-muted">Everyone signs in with their own account and sees only what their role needs.</p>
          <div className="card mt-10 grid divide-y divide-rule md:grid-cols-3 md:divide-x md:divide-y-0">
            {ROLES.map(({ icon: Icon, name, points }) => (
              <div key={name} className="p-7 transition-colors duration-200 hover:bg-brand-soft/40">
                <Icon aria-hidden className="size-7 text-brand" strokeWidth={1.75} />
                <h3 className="mt-4 text-xl font-semibold">{name}</h3>
                <ul className="mt-3 grid gap-2.5 text-[0.9375rem] text-muted">
                  {points.map(p => <li key={p} className="flex gap-2.5"><span aria-hidden className="mt-2.5 size-1.5 shrink-0 rounded-full bg-brand" />{p}</li>)}
                </ul>
              </div>
            ))}
          </div>
        </section>

        <section id="report" className="scroll-mt-20 border-y border-rule bg-paper">
          <div className="mx-auto grid max-w-6xl gap-12 px-5 py-20 lg:grid-cols-2">
            <div>
              <h2 className="text-3xl font-semibold md:text-4xl">Evidence you can check line by line</h2>
              <p className="mt-3 text-muted">Reviewers see the student's own text, marked like a paper, with the source sentence next to every highlight.</p>
              <dl className="mt-8 grid gap-5">
                {[
                  ["hl-copied", "Copied word for word", "Five or more words in a row match a source. Counted as a share of the student's own words."],
                  ["hl-reworded", "Reworded", "A sentence says the same thing as a source sentence with different words."],
                  ["hl-uncited", "No citation nearby", "A match with no (Author, year) or [1] reference close to it."],
                  ["hl-excluded", "Not counted", "Quotations and the reference list, so honest quoting is never penalised."],
                ].map(([c, t, d]) => (
                  <div key={t} className="grid grid-cols-[8.5rem_1fr] gap-4">
                    <dt><span className={`${c} font-serif`}>{t}</span></dt>
                    <dd className="text-[0.9375rem] text-muted">{d}</dd>
                  </div>
                ))}
              </dl>
            </div>
            <div className="grid content-start gap-6">
              <div className="card p-6">
                <h3 className="font-semibold">Measured on essays it had never seen</h3>
                <table className="mt-4 w-full text-left text-[0.9375rem]">
                  <thead className="text-sm text-muted"><tr><th className="pb-2 font-normal">Test set</th><th className="pb-2 text-right font-normal">Copies caught</th><th className="pb-2 text-right font-normal">False alarms</th></tr></thead>
                  <tbody className="tnum">
                    <tr className="border-t border-rule"><td className="py-2.5">Held-out essays</td><td className="py-2.5 text-right font-semibold">28 of 28</td><td className="py-2.5 text-right font-semibold">0 of 12</td></tr>
                    <tr className="border-t border-rule"><td className="py-2.5">Tuning essays</td><td className="py-2.5 text-right font-semibold">42 of 42</td><td className="py-2.5 text-right font-semibold">0 of 18</td></tr>
                  </tbody>
                </table>
                <p className="mt-4 text-sm text-muted">Words-only matching missed one heavy paraphrase; the meaning check (MiniLM embeddings) caught it. The AI-writing signal is a weak hint and never decides a case on its own.</p>
              </div>
              <div className="card p-6">
                <h3 className="font-semibold">What it runs on</h3>
                <ul className="mt-4 grid grid-cols-2 gap-x-6 gap-y-2.5 text-[0.9375rem]">
                  {[["Camunda 8.8", "workflow and user tasks"], ["6 DMN tables", "validity, scores, risk, route"], ["Spring Boot 4", "API and job workers"], ["MiniLM embeddings", "catches reworded sentences"], ["PostgreSQL / H2", "cases and audit trail"], ["Docker Compose", "app, database, embeddings, mail"]].map(([a, b]) => (
                    <li key={a}><b className="font-semibold">{a}</b><span className="block text-sm text-muted">{b}</span></li>
                  ))}
                </ul>
              </div>
            </div>
          </div>
        </section>

        <section className="mx-auto max-w-6xl px-5 py-20 text-center">
          <h2 className="text-3xl font-semibold md:text-4xl">Try it with a demo account</h2>
          <p className="mx-auto mt-3 max-w-xl text-muted">Sign in as a student to upload an essay, then as faculty or the integrity board to review it.</p>
          <div className="mt-8 flex flex-wrap justify-center gap-3">{primaryLight}{!user && <Link to="/register" className={btnSecondary}>Create a student account</Link>}</div>
        </section>
      </main>

      <footer className="border-t border-rule">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-4 px-5 py-8 text-sm text-muted">
          <span className="inline-flex items-center gap-2"><LogoMark className="size-6" />Integrity Desk, a Project-Based Learning project at SRM IST</span>
          <span>Scores point reviewers to evidence. People make every decision.</span>
        </div>
      </footer>
    </div>
  );
}
