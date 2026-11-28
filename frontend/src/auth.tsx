import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from "react";
import { Navigate, useLocation } from "react-router-dom";
import { api, SIGNED_OUT, type Role, type User } from "./api/client";

type AuthState = { user: User | null; ready: boolean; setUser: (u: User | null) => void; signOut: () => Promise<void> };
const Ctx = createContext<AuthState>({ user: null, ready: false, setUser: () => {}, signOut: async () => {} });

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [ready, setReady] = useState(false);
  useEffect(() => {
    api.me().then(setUser).catch(() => setUser(null)).finally(() => setReady(true));
    const gone = () => setUser(null);
    window.addEventListener(SIGNED_OUT, gone);
    return () => window.removeEventListener(SIGNED_OUT, gone);
  }, []);
  const signOut = useCallback(async () => { try { await api.logout(); } finally { setUser(null); } }, []);
  return <Ctx.Provider value={{ user, ready, setUser, signOut }}>{children}</Ctx.Provider>;
}

export const useAuth = () => useContext(Ctx);

export const HOME: Record<Role, string> = { STUDENT: "/app/home", FACULTY: "/app/inbox", BOARD: "/app/inbox" };

/** Shows the page only to signed-in users with one of the given roles. */
export function RequireRole({ roles, children }: { roles: Role[]; children: ReactNode }) {
  const { user, ready } = useAuth();
  const loc = useLocation();
  if (!ready) return <p className="p-10 text-muted">Checking your session...</p>;
  if (!user) return <Navigate to="/login" replace state={{ from: loc.pathname }} />;
  if (!roles.includes(user.role)) return <Navigate to={HOME[user.role]} replace />;
  return <>{children}</>;
}
