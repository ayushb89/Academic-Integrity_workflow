// Every number shown in the portal comes from these backend calls; nothing is computed or invented in the browser.
export type Measurements = {
  wordCount: number; eligibleTokens: number; matchedTokens: number; quotedTokens: number; bibliographyTokens: number;
  totalWindows: number; matchedWindows: number; shingleSize: number; paraphraseTokens: number; paraphraseSentences: number;
  citationIssueCount: number; evidenceComplete: boolean; poolSize: number; bestMatchSource: string; bestMatchKind: string;
  matchedSources: string[]; matchedPassages: string[]; paraphraseMatches: string[]; phraseHits: number;
  aiPhrasesFound: string[]; sentenceCount: number; avgSentenceLength: number; lengthVariation: number; comparisonWarning?: string;
  semanticCheck?: string; semanticSentences?: number; peerMatches?: string[];
};
export type Span = { start: number; end: number; kind: "COPIED" | "REWORDED" | "EXCLUDED"; cited: boolean; source: string;
  words?: number; similarity?: number; sourceSentence?: string; method?: string };
export type Style = { styleBaselineDocs: number; styleShift: number | null; styleNote: string; styleChanges?: string[] };
export type Analytics = { total: number; byStatus: Record<string, number>; byRisk: Record<string, number>; byOutcome: Record<string, number>; byCourse: Record<string, number>;
  decided: number; avgSecondsToDecision: number | null; flaggedConfirmed: number; flaggedCleared: number; notifications: Record<string, number>;
  autoEscalations: number; analysisOutages: number; peerRechecks: number; submissionsPerDay: Record<string, number> };
export type HistoryRow = { id: string; fileName: string; courseCode: string; createdAt: string; status: string; riskLevel: string | null; similarityScore: number | null; finalOutcome: string | null; counted: string };
export type History = { studentId: string; priorOffences: number; confirmed: number; openHigh: number; clearedHigh: number; recordedBefore: number; submissions: number; cases: HistoryRow[] };
export type BatchResult = { courseCode: string; files: number; started: number; results: { file: string; studentId: string; studentName: string; status: string; documentId?: string; reason?: string }[] };
export type Decisions = { calculate_scores?: string; assess_integrity_risk?: string; priorOffences?: number; error?: string };
export type IntegrityCase = {
  id: string; studentId: string; studentName: string; courseCode: string; fileName: string; sha256: string; processId: string;
  processInstanceKey: number | null; status: string; riskLevel: string | null; similarityScore: number | null;
  paraphraseScore: number | null; aiHeuristicScore: number | null; reviewRoute: string | null; finalOutcome: string | null;
  declaredReferences: string | null; createdAt: string; updatedAt: string;
};
export type AuditRow = { id: number; eventType: string; actor: string; detail: string; createdAt: string };
export type EvidenceRow = { id: number; sourceName: string; sourceKind: string; matchedWindows: number; matchedTokens: number; paraphraseSentences: number };
export type ReviewRow = { id: number; taskName: string; actor: string; action: string; notes: string; createdAt: string };
export type NotificationRow = { id: string; caseId?: string; recipient: string; notificationType: string; subject: string; body: string; channel: string; createdAt: string };
export type CaseDetails = { case: IntegrityCase; timeline: AuditRow[]; evidence: EvidenceRow[]; reviews: ReviewRow[]; notifications: NotificationRow[] };
export type Task = { key: string; name: string; elementId: string; processId: string; processInstanceKey: string;
  assignee: string | null; created: string; variables: Record<string, string> };
export type Pool = { libraryFolder: string; count: number; sources: { name: string; kind: string; words: number }[] };
export type Role = "STUDENT" | "FACULTY" | "BOARD";
export type User = { username: string; role: Role; displayName: string; studentId: string | null };
export type SystemStatus = { analysisService: "UP" | "DOWN"; changedBy: string; changedAt: string };

/** Fired when the server says the session is gone, so the app can send the user back to sign-in. */
export const SIGNED_OUT = "integrity:signed-out";

async function call<T>(url: string, init?: RequestInit): Promise<T> {
  const res = await fetch(url, { credentials: "same-origin", ...init });
  const text = await res.text();
  let body: unknown = null;
  try { body = text ? JSON.parse(text) : null; } catch { body = { reason: text }; }
  if (!res.ok) {
    if (res.status === 401 && !url.includes("/auth/")) window.dispatchEvent(new Event(SIGNED_OUT));
    const b = body as { reason?: string; message?: string; error?: string } | null;
    throw new Error(b?.reason || b?.message || (res.status === 403 ? "You don't have access to this." : b?.error) || `HTTP ${res.status}`);
  }
  return body as T;
}
const json = (method: string, data: unknown): RequestInit => ({ method, headers: { "Content-Type": "application/json" }, body: JSON.stringify(data) });

export const api = {
  me: () => call<User>("/api/v1/auth/me"),
  login: (username: string, password: string, role: Role) => call<User>("/api/v1/auth/login", json("POST", { username, password, role })),
  register: (d: { name: string; studentId: string; username: string; password: string; email?: string }) => call<User>("/api/v1/auth/register", json("POST", d)),
  logout: () => call<{ status: string }>("/api/v1/auth/logout", { method: "POST" }),
  status: () => call<SystemStatus>("/api/v1/system/status"),
  setOutage: (down: boolean) => call<SystemStatus>("/api/v1/system/outage", json("POST", { down })),
  analyze: (form: FormData) => call<{ status: string; fileName: string; sha256: string; text: string; spans: Span[]; measurements: Measurements; decisions: Decisions; style?: Style }>("/api/v1/analyze", { method: "POST", body: form }),
  submit: (form: FormData) => call<{ status: string; processId: string; processInstanceKey: number; documentId: string; sha256: string }>("/api/v1/submit-file", { method: "POST", body: form }),
  report: (id: string) => call<{ measurements: Measurements; recordedRiskLevel: string | null; text: string; spans: Span[]; style?: Style }>(`/api/v1/documents/${encodeURIComponent(id)}/report`),
  cases: () => call<IntegrityCase[]>("/api/v1/cases"),
  caseDetails: (id: string) => call<CaseDetails>(`/api/v1/cases/${encodeURIComponent(id)}`),
  appeal: (id: string, reason: string) => call<{ status: string }>(`/api/v1/cases/${encodeURIComponent(id)}/appeal`, json("POST", { reason })),
  tasks: () => call<Task[]>("/api/v1/tasks"),
  complete: (key: string, variables: Record<string, unknown>) => call<{ status: string }>(`/api/v1/tasks/${key}/complete`, json("POST", { variables })),
  pool: () => call<Pool>("/api/v1/pool"),
  history: (studentId: string, exclude?: string) => call<History>(`/api/v1/students/${encodeURIComponent(studentId)}/history${exclude ? `?exclude=${encodeURIComponent(exclude)}` : ""}`),
  analytics: () => call<Analytics>("/api/v1/analytics"),
  batch: (form: FormData) => call<BatchResult>("/api/v1/batch", { method: "POST", body: form }),
  notifications: () => call<NotificationRow[]>("/api/v1/notifications"),
};

/** Camunda returns variable values as JSON text: "\"abc\"", "17", "[...]". */
export function parseVar(v: string | undefined): unknown {
  if (v === undefined) return undefined;
  try { return JSON.parse(v); } catch { return v; }
}
