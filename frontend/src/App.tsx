import { HashRouter, Navigate, Route, Routes } from "react-router-dom";
import { AuthProvider, HOME, RequireRole, useAuth } from "./auth";
import AppShell from "./components/AppShell";
import Landing from "./pages/Landing";
import { LoginPage, RegisterPage } from "./pages/LoginPage";
import StudentHome from "./pages/StudentHome";
import SubmitPage from "./pages/SubmitPage";
import CasesPage from "./pages/CasesPage";
import CaseDetailPage from "./pages/CaseDetailPage";
import InboxPage from "./pages/InboxPage";
import PoolPage from "./pages/PoolPage";
import SystemPage from "./pages/SystemPage";
import MessagesPage from "./pages/MessagesPage";
import BatchPage from "./pages/BatchPage";
import AnalyticsPage from "./pages/AnalyticsPage";

function AppHome() {
  const { user } = useAuth();
  return <Navigate to={user ? HOME[user.role] : "/login"} replace />;
}

const ALL = ["STUDENT", "FACULTY", "BOARD"] as const;
const STAFF = ["FACULTY", "BOARD"] as const;

export default function App() {
  return (
    <AuthProvider>
      <HashRouter>
        <Routes>
          <Route path="/" element={<Landing />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/app" element={<RequireRole roles={[...ALL]}><AppShell /></RequireRole>}>
            <Route index element={<AppHome />} />
            <Route path="home" element={<RequireRole roles={["STUDENT"]}><StudentHome /></RequireRole>} />
            <Route path="submit" element={<RequireRole roles={["STUDENT"]}><SubmitPage /></RequireRole>} />
            <Route path="cases" element={<CasesPage />} />
            <Route path="cases/:id" element={<CaseDetailPage />} />
            <Route path="inbox" element={<InboxPage />} />
            <Route path="messages" element={<MessagesPage />} />
            <Route path="pool" element={<RequireRole roles={[...STAFF]}><PoolPage /></RequireRole>} />
            <Route path="system" element={<RequireRole roles={[...STAFF]}><SystemPage /></RequireRole>} />
            <Route path="batch" element={<RequireRole roles={[...STAFF]}><BatchPage /></RequireRole>} />
            <Route path="analytics" element={<RequireRole roles={[...STAFF]}><AnalyticsPage /></RequireRole>} />
          </Route>
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </HashRouter>
    </AuthProvider>
  );
}
