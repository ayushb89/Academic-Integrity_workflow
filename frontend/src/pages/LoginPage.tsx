import { useState, type FormEvent } from "react";
import { Link, Navigate, useLocation, useNavigate } from "react-router-dom";
import { Eye, EyeOff, Gavel, GraduationCap, ClipboardCheck } from "lucide-react";
import { api, type Role } from "../api/client";
import { HOME, useAuth } from "../auth";
import { Logo } from "../components/Logo";
import { Alert, Field, Words, btnPrimary, inputCls } from "../components/ui";

const ROLES: { id: Role; label: string; icon: typeof GraduationCap }[] = [
  { id: "STUDENT", label: "Student", icon: GraduationCap },
  { id: "FACULTY", label: "Faculty", icon: ClipboardCheck },
  { id: "BOARD", label: "Integrity board", icon: Gavel },
];
// Demo accounts created by the backend on first start (DemoUsers.java). Shown so the review panel can try each role.
const DEMO: Record<Role, { u: string; p: string; who: string }[]> = {
  STUDENT: [{ u: "asha", p: "Student@123", who: "Asha Rao, no history" }, { u: "rohan", p: "Student@123", who: "Rohan Verma, 1 earlier offence" }, { u: "neha", p: "Student@123", who: "Neha Kapoor, 2 earlier offences" }],
  FACULTY: [{ u: "meena", p: "Faculty@123", who: "Dr. Meena Iyer" }],
  BOARD: [{ u: "krao", p: "Board@123", who: "Prof. K. Rao" }],
};

function BrandPanel() {
  return (
    <div className="relative hidden overflow-hidden p-4 lg:block">
      <div className="relative flex h-full flex-col justify-between overflow-hidden rounded-[28px] bg-brand-soft p-10">
        <img src="https://images.unsplash.com/photo-1564981797816-1043664bf78d?auto=format&fit=crop&w=1400&q=70" alt="" className="absolute inset-0 size-full object-cover" />
        <div aria-hidden className="absolute inset-0 bg-[linear-gradient(180deg,rgba(255,255,255,0.97)_0%,rgba(255,255,255,0.9)_38%,rgba(255,255,255,0)_66%,rgba(11,18,32,0.35)_100%)]" />
        <Link to="/" aria-label="Integrity Desk home" className="relative"><Logo /></Link>
        <div className="relative">
          <p className="max-w-md text-[2.4rem] font-bold leading-[1.06] tracking-[-0.035em] text-ink">Every highlight has a source. <Words text="Every decision has a person." base={400} className="text-brand" /></p>
        </div>
        <ul className="relative grid gap-2.5">
          {ROLES.map(({ id, label, icon: Icon }, i) => (
            <li key={id} className="flex items-center gap-3.5 rounded-2xl border border-white/60 bg-white/85 p-3.5 shadow-sm backdrop-blur-md">
              <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-brand-soft text-brand"><Icon className="size-5" aria-hidden /></span>
              <span><span className="block font-semibold">{label}</span><span className="text-sm text-muted">{["Upload work, follow the case, answer reviewers and appeal.", "Review flagged cases, or check by hand when the checker is down.", "Decide serious cases and appeals with the student's full history."][i]}</span></span>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}

export function LoginPage() {
  const { user, setUser } = useAuth();
  const nav = useNavigate();
  const loc = useLocation() as { state?: { from?: string } };
  const [role, setRole] = useState<Role>("STUDENT");
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [show, setShow] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  if (user) return <Navigate to={HOME[user.role]} replace />;

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true); setError(null);
    try {
      const u = await api.login(username, password, role);
      setUser(u);
      nav(loc.state?.from?.startsWith("/app") ? loc.state.from : HOME[u.role], { replace: true });
    } catch (err) { setError((err as Error).message); }
    finally { setBusy(false); }
  }

  return (
    <div className="grid min-h-dvh bg-paper lg:grid-cols-[1fr_1fr]">
      <BrandPanel />
      <main className="flex items-center justify-center px-5 py-12">
        <div className="w-full max-w-md">
          <Link to="/" className="mb-10 inline-block lg:hidden"><Logo /></Link>
          <h1 className="text-4xl font-semibold">Sign in</h1>
          <p className="mt-2 text-muted">Choose who you are, then enter your account details.</p>

          <div role="tablist" aria-label="Account type" className="mt-8 grid grid-cols-3 gap-1 rounded-xl bg-desk p-1">
            {ROLES.map(({ id, label, icon: Icon }) => (
              <button key={id} role="tab" type="button" aria-selected={role === id} onClick={() => { setRole(id); setError(null); }}
                className={`press flex flex-col items-center gap-1 rounded-lg px-2 py-2.5 text-sm font-semibold sm:flex-row sm:justify-center sm:gap-2 ${role === id ? "bg-paper text-brand shadow-sm" : "text-muted hover:text-ink"}`}>
                <Icon aria-hidden className="size-4" />{label}
              </button>
            ))}
          </div>

          <form onSubmit={submit} className="mt-6 grid gap-4">
            <Field label="Username"><input className={inputCls} value={username} onChange={e => setUsername(e.target.value)} autoComplete="username" autoCapitalize="none" spellCheck={false} required /></Field>
            <Field label="Password">
              <div className="relative">
                <input className={`${inputCls} pr-11`} type={show ? "text" : "password"} value={password} onChange={e => setPassword(e.target.value)} autoComplete="current-password" required />
                <button type="button" onClick={() => setShow(!show)} aria-label={show ? "Hide password" : "Show password"} className="absolute inset-y-0 right-0 grid w-11 place-items-center text-muted hover:text-ink">
                  {show ? <EyeOff className="size-4.5" /> : <Eye className="size-4.5" />}
                </button>
              </div>
            </Field>
            {error && <Alert>{error}</Alert>}
            <button type="submit" className={`${btnPrimary} w-full py-3`} disabled={busy}>{busy ? "Signing in..." : `Sign in as ${ROLES.find(r => r.id === role)!.label.toLowerCase()}`}</button>
          </form>

          {role === "STUDENT" && <p className="mt-5 text-center text-sm text-muted">New student? <Link to="/register" className="font-semibold text-brand underline underline-offset-4">Create an account</Link></p>}

          <details className="mt-8 rounded-xl border border-rule p-4 text-sm">
            <summary className="font-semibold">Demo accounts for the review panel</summary>
            <ul className="mt-3 grid gap-2">
              {DEMO[role].map(d => (
                <li key={d.u} className="flex items-center justify-between gap-3">
                  <span><b>{d.u}</b> <span className="text-muted">/ {d.p}</span><span className="block text-muted">{d.who}</span></span>
                  <button type="button" className="rounded-lg border border-rule px-3 py-1.5 font-semibold hover:border-ink" onClick={() => { setUsername(d.u); setPassword(d.p); }}>Use</button>
                </li>
              ))}
            </ul>
          </details>
        </div>
      </main>
    </div>
  );
}

export function RegisterPage() {
  const { user, setUser } = useAuth();
  const nav = useNavigate();
  const [f, setF] = useState({ name: "", studentId: "", username: "", password: "", email: "" });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  if (user) return <Navigate to={HOME[user.role]} replace />;
  const set = (k: keyof typeof f) => (e: { target: { value: string } }) => setF({ ...f, [k]: e.target.value });

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true); setError(null);
    try { const u = await api.register(f); setUser(u); nav(HOME[u.role], { replace: true }); }
    catch (err) { setError((err as Error).message); }
    finally { setBusy(false); }
  }

  return (
    <div className="grid min-h-dvh bg-paper lg:grid-cols-[1fr_1fr]">
      <BrandPanel />
      <main className="flex items-center justify-center px-5 py-12">
        <div className="w-full max-w-md">
          <Link to="/" className="mb-10 inline-block lg:hidden"><Logo /></Link>
          <h1 className="text-4xl font-semibold">Create a student account</h1>
          <p className="mt-2 text-muted">Faculty and board accounts are created by the integrity office.</p>
          <form onSubmit={submit} className="mt-8 grid gap-4">
            <Field label="Full name"><input className={inputCls} value={f.name} onChange={set("name")} autoComplete="name" required /></Field>
            <Field label="Register number" hint="As printed on your ID card, for example SRM-2026-021."><input className={inputCls} value={f.studentId} onChange={set("studentId")} required /></Field>
            <Field label="Username"><input className={inputCls} value={f.username} onChange={set("username")} autoComplete="username" autoCapitalize="none" spellCheck={false} required /></Field>
            <Field label="E-mail (optional)" hint="Where decision notices are sent."><input className={inputCls} type="email" value={f.email} onChange={set("email")} autoComplete="email" /></Field>
            <Field label="Password" hint="At least 8 characters."><input className={inputCls} type="password" value={f.password} onChange={set("password")} autoComplete="new-password" minLength={8} required /></Field>
            {error && <Alert>{error}</Alert>}
            <button type="submit" className={`${btnPrimary} w-full py-3`} disabled={busy}>{busy ? "Creating account..." : "Create account"}</button>
          </form>
          <p className="mt-5 text-center text-sm text-muted">Already have an account? <Link to="/login" className="font-semibold text-brand underline underline-offset-4">Sign in</Link></p>
        </div>
      </main>
    </div>
  );
}
