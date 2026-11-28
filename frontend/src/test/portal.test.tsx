import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import ReferenceBuilder from "../components/ReferenceBuilder";
import EvidenceReport from "../components/EvidenceReport";
import MarkedScript from "../components/MarkedScript";
import { TaskForm, specFor } from "../pages/InboxPage";
import type { Measurements, Task } from "../api/client";

const m: Measurements = { wordCount: 60, eligibleTokens: 50, matchedTokens: 10, quotedTokens: 5, bibliographyTokens: 5, totalWindows: 56,
  matchedWindows: 6, shingleSize: 5, paraphraseTokens: 0, paraphraseSentences: 0, citationIssueCount: 1, evidenceComplete: true, poolSize: 3,
  bestMatchSource: "climate.txt", bestMatchKind: "LIBRARY", matchedSources: ["climate.txt [LIBRARY]: 6 matching windows"],
  matchedPassages: ["chars 0-50 (10 words, NO citation): burning fossil fuels"], paraphraseMatches: [], phraseHits: 0, aiPhrasesFound: [],
  sentenceCount: 3, avgSentenceLength: 20, lengthVariation: 0.3 };

test("reference list can grow and shrink and reports only filled entries", async () => {
  const seen: string[][] = [];
  render(<ReferenceBuilder onChange={r => seen.push(r)} />);
  await userEvent.type(screen.getByLabelText("Reference 1"), "Sharma 2021");
  await userEvent.click(screen.getByRole("button", { name: "Add reference" }));
  expect(screen.getByLabelText("Reference 2")).toBeInTheDocument();
  await userEvent.click(screen.getByRole("button", { name: "Remove reference 2" }));
  expect(screen.queryByLabelText("Reference 2")).not.toBeInTheDocument();
  expect(seen.at(-1)).toEqual(["Sharma 2021"]);
});

test("evidence report shows measured values, and the DMN priority only when the cluster returned it", () => {
  const { rerender } = render(<EvidenceReport m={m} />);
  expect(screen.getByText("20")).toBeInTheDocument();                       // 10 of 50 own words, computed from real counts
  expect(screen.queryByText("Review priority (decision rules)")).not.toBeInTheDocument();
  rerender(<EvidenceReport m={m} decisions={{ calculate_scores: '{"similarityScore":20,"paraphraseScore":0,"aiHeuristicScore":0}', assess_integrity_risk: '{"riskLevel":"HIGH","reviewRequired":true}' }} />);
  expect(screen.getByText("Review priority (decision rules)")).toBeInTheDocument();
  expect(screen.getByText("High")).toBeInTheDocument();
  rerender(<EvidenceReport m={m} decisions={{ error: "cluster down" }} />);
  expect(screen.getByRole("status")).toHaveTextContent("could not be reached");
});

test("marked script highlights exactly the reported characters and numbers the notes", () => {
  const text = "My own intro. Burning fossil fuels generates greenhouse gas emissions. My own end.";
  const start = text.indexOf("Burning"), end = text.indexOf(" My own end") - 1;
  render(<MarkedScript text={text} spans={[{ start, end, kind: "COPIED", cited: false, source: "climate.txt", words: 7 }]} />);
  const mark = document.getElementById("mark-1")!;
  expect(mark.textContent).toBe("Burning fossil fuels generates greenhouse gas emissions1");
  expect(mark.className).toContain("mark-uncited");
  expect(screen.getByText(/Copied word for word from climate.txt/)).toBeInTheDocument();
});

test("faculty form requires a decision and asks for a question only when clarifying", async () => {
  const task: Task = { key: "1", name: "Faculty Review", elementId: "Task_FacultyReview", processId: "academic_integrity_pipeline",
    processInstanceKey: "9", assignee: null, created: "", variables: {} };
  render(<TaskForm task={task} onDone={() => {}} />);
  const submit = screen.getByRole("button", { name: "Record decision" });
  expect(submit).toBeDisabled();
  expect(screen.queryByLabelText("Question for the student")).not.toBeInTheDocument();
  await userEvent.click(screen.getByLabelText(/Ask the student to clarify/));
  expect(screen.getByLabelText("Question for the student")).toBeInTheDocument();
  await userEvent.type(screen.getByLabelText("Question for the student"), "Where is paragraph 2 from?");
  await userEvent.type(screen.getByLabelText("Decision reason"), "Need source");
  expect(submit).toBeEnabled();
});

test("every user task of both processes has a matching form", () => {
  for (const id of ["Task_FacultyReview", "Task_Clarify", "Task_ReviewItem", "Task_BoardDecision", "Task_AppealReview", "Task_Manual"])
    expect(specFor({ elementId: id, processId: "academic_integrity_pipeline" }).fields.length).toBeGreaterThan(0);
  expect(specFor({ elementId: "Task_FacultyReview", processId: "AIAcademicIntegrityProcess" }).fields.map(f => f.key)).toEqual(["decisionReason"]);
  expect(specFor({ elementId: "Task_AdminManualScan", processId: "AIAcademicIntegrityProcess" }).fields.length).toBe(3);
  void within;
});

function mockFetch(routes: Record<string, unknown>) {
  globalThis.fetch = (async (url: string) => {
    const key = Object.keys(routes).find(k => String(url).includes(k));
    if (!key) return new Response(JSON.stringify({ reason: "Please sign in first." }), { status: 401 });
    return new Response(JSON.stringify(routes[key]), { status: 200 });
  }) as typeof fetch;
}

test("landing page shows the live checking status and leads to sign-in", async () => {
  mockFetch({ "/system/status": { analysisService: "DOWN", changedBy: "x", changedAt: "" } });
  const { MemoryRouter } = await import("react-router-dom");
  const { default: Landing } = await import("../pages/Landing");
  render(<MemoryRouter><Landing /></MemoryRouter>);
  expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Every assignment checked");
  expect(screen.getAllByRole("link", { name: "Sign in" })[0]).toHaveAttribute("href", "/login");
  expect(await screen.findByText(/faculty are checking by hand/)).toBeInTheDocument();
  expect(screen.getByText(/If automatic checking is down, a teacher checks it/)).toBeInTheDocument();
});

test("signed-out visitors are sent to sign-in, and the demo account fills the form", async () => {
  mockFetch({ "/system/status": { analysisService: "UP", changedBy: "x", changedAt: "" } });
  const { MemoryRouter, Routes, Route } = await import("react-router-dom");
  const { AuthProvider, RequireRole } = await import("../auth");
  const { LoginPage } = await import("../pages/LoginPage");
  render(<AuthProvider><MemoryRouter initialEntries={["/app/submit"]}><Routes>
    <Route path="/login" element={<LoginPage />} />
    <Route path="/app/submit" element={<RequireRole roles={["STUDENT"]}><p>secret</p></RequireRole>} />
  </Routes></MemoryRouter></AuthProvider>);
  expect(await screen.findByRole("heading", { name: "Sign in" })).toBeInTheDocument();
  expect(screen.queryByText("secret")).not.toBeInTheDocument();
  await userEvent.click(screen.getByRole("tab", { name: /Faculty/ }));
  await userEvent.click(screen.getByText("Demo accounts for the review panel"));
  await userEvent.click(screen.getByRole("button", { name: "Use" }));
  expect(screen.getByLabelText("Username")).toHaveValue("meena");
  expect(screen.getByRole("button", { name: "Sign in as faculty" })).toBeEnabled();
});

test("a faculty user cannot open student-only pages", async () => {
  mockFetch({ "/auth/me": { username: "meena", role: "FACULTY", displayName: "Dr. Meena Iyer", studentId: null } });
  const { MemoryRouter, Routes, Route } = await import("react-router-dom");
  const { AuthProvider, RequireRole } = await import("../auth");
  render(<AuthProvider><MemoryRouter initialEntries={["/app/submit"]}><Routes>
    <Route path="/app/submit" element={<RequireRole roles={["STUDENT"]}><p>upload form</p></RequireRole>} />
    <Route path="/app/inbox" element={<p>review queue</p>} />
  </Routes></MemoryRouter></AuthProvider>);
  expect(await screen.findByText("review queue")).toBeInTheDocument();
  expect(screen.queryByText("upload form")).not.toBeInTheDocument();
});
