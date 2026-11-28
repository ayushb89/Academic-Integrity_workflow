import { useState, type ReactNode } from "react";
import { NavLink, Outlet, useNavigate } from "react-router-dom";
import { BarChart3, Bell, ClipboardCheck, FolderUp, FileUp, Files, Gavel, Home, Library, LogOut, Menu, MessageCircleQuestion, ServerCog, X } from "lucide-react";
import { api } from "../api/client";
import { usePolling } from "../api/usePolling";
import { useAuth } from "../auth";
import { Logo } from "./Logo";

type Item = { to: string; label: string; icon: ReactNode };
const ic = "size-[18px]";
const NAV: Record<string, Item[]> = {
  STUDENT: [
    { to: "/app/home", label: "Overview", icon: <Home className={ic} /> },
    { to: "/app/submit", label: "Submit assignment", icon: <FileUp className={ic} /> },
    { to: "/app/cases", label: "My submissions", icon: <Files className={ic} /> },
    { to: "/app/inbox", label: "Questions for me", icon: <MessageCircleQuestion className={ic} /> },
    { to: "/app/messages", label: "Messages", icon: <Bell className={ic} /> },
  ],
  FACULTY: [
    { to: "/app/inbox", label: "Review queue", icon: <ClipboardCheck className={ic} /> },
    { to: "/app/cases", label: "All cases", icon: <Files className={ic} /> },
    { to: "/app/messages", label: "Reminders", icon: <Bell className={ic} /> },
    { to: "/app/batch", label: "Batch upload", icon: <FolderUp className={ic} /> },
    { to: "/app/analytics", label: "Analytics", icon: <BarChart3 className={ic} /> },
    { to: "/app/pool", label: "Reference library", icon: <Library className={ic} /> },
    { to: "/app/system", label: "Checking service", icon: <ServerCog className={ic} /> },
  ],
  BOARD: [
    { to: "/app/inbox", label: "Board decisions", icon: <Gavel className={ic} /> },
    { to: "/app/cases", label: "All cases", icon: <Files className={ic} /> },
    { to: "/app/messages", label: "Escalations", icon: <Bell className={ic} /> },
    { to: "/app/batch", label: "Batch upload", icon: <FolderUp className={ic} /> },
    { to: "/app/analytics", label: "Analytics", icon: <BarChart3 className={ic} /> },
    { to: "/app/pool", label: "Reference library", icon: <Library className={ic} /> },
    { to: "/app/system", label: "Checking service", icon: <ServerCog className={ic} /> },
  ],
};
const ROLE_NAME: Record<string, string> = { STUDENT: "Student", FACULTY: "Faculty", BOARD: "Integrity board" };

export default function AppShell() {
  const { user, signOut } = useAuth();
  const nav = useNavigate();
  const [open, setOpen] = useState(false);
  const status = usePolling(api.status, 10000);
  if (!user) return null;
  const items = NAV[user.role];
  const initials = user.displayName.replace(/^(Dr|Prof)\.\s*/, "").split(/\s+/).map(s => s[0]).slice(0, 2).join("");
  const out = async () => { await signOut(); nav("/login"); };

  const sidebar = (
    <div className="flex h-full flex-col">
      <div className="px-5 pb-7 pt-6"><NavLink to="/" aria-label="Integrity Desk home" ><Logo /></NavLink></div>
      <p className="px-6 pb-2 text-xs font-semibold text-muted">{ROLE_NAME[user.role]} workspace</p>
      <nav aria-label="Main" className="grid gap-1 px-3">
        {items.map(i => (
          <NavLink key={i.to} to={i.to} onClick={() => setOpen(false)}
            className={({ isActive }) => `lift relative flex items-center gap-3 rounded-lg px-3 py-2.5 text-[0.9375rem] ${isActive ? "bg-brand-soft font-semibold text-brand" : "text-muted hover:bg-desk hover:text-ink"}`}>
            {i.icon}{i.label}
          </NavLink>
        ))}
      </nav>
      <div className="mt-auto border-t border-rule p-4">
        <div className="flex items-center gap-3">
          <span aria-hidden className="grid size-9 place-items-center rounded-full bg-brand-soft font-semibold text-brand">{initials}</span>
          <div className="min-w-0">
            <p className="truncate font-semibold leading-tight">{user.displayName}</p>
            <p className="truncate text-sm text-muted">{ROLE_NAME[user.role]}{user.studentId ? `, ${user.studentId}` : ""}</p>
          </div>
        </div>
        <button onClick={out} className="press mt-3 flex w-full items-center justify-center gap-2 rounded-full border border-rule py-2 text-sm font-semibold hover:border-edge"><LogOut className="size-4" />Sign out</button>
      </div>
    </div>
  );

  return (
    <div className="min-h-dvh lg:grid lg:grid-cols-[16.5rem_1fr]">
      <a href="#main" className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-50 focus:rounded focus:bg-paper focus:p-2">Skip to content</a>
      <aside className="sticky top-0 hidden h-dvh border-r border-rule bg-paper lg:block">{sidebar}</aside>
      <header className="sticky top-0 z-30 flex items-center justify-between border-b border-rule bg-paper px-4 py-3 lg:hidden">
        <Logo />
        <button onClick={() => setOpen(true)} aria-label="Open menu" className="rounded-lg p-2 hover:bg-desk"><Menu /></button>
      </header>
      {open && (
        <div className="fixed inset-0 z-40 lg:hidden" role="dialog" aria-modal="true" aria-label="Menu">
          <div className="absolute inset-0 bg-ink/40" onClick={() => setOpen(false)} />
          <div className="absolute inset-y-0 left-0 w-72 bg-paper shadow-xl">
            <button onClick={() => setOpen(false)} aria-label="Close menu" className="absolute right-3 top-4 rounded-lg p-2 hover:bg-desk"><X /></button>
            {sidebar}
          </div>
        </div>
      )}
      <div className="min-w-0">
        {status.data?.analysisService === "DOWN" && (
          <div role="status" className="border-b border-[#EBD3A8] bg-[#FDF6EA] px-5 py-2.5 text-sm md:px-10">
            <b>Automatic checking is down.</b> New submissions are still accepted and go straight to a faculty member for a manual check.
          </div>
        )}
        <main id="main" className="mx-auto max-w-6xl px-5 py-8 md:px-12 md:py-12"><Outlet /></main>
      </div>
    </div>
  );
}
