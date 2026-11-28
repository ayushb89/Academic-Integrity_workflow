# AI-Driven Academic Integrity & Plagiarism Review Pipeline

SRM IST, PBL 2. Camunda 8.8 (SaaS) + Spring Boot 4 + React. Students upload a PDF/DOCX/TXT assignment; the system parses it,
compares it with a reference library and other students' submissions, scores the evidence with DMN tables, and routes the case
to faculty, the disciplinary board and an appeal panel. **Scores prioritise human review; they never prove misconduct.**

## New in this version

| Feature | Where | Notes |
|---|---|---|
| Meaning-based matching (sentence embeddings) | `embedder/` service (MiniLM, ONNX) + `ScanEngine` step 5b | Catches heavy rewording that shares few words. Threshold 0.65; benchmark in `docs/BENCHMARK.md`. Optional: if the service is down the check falls back to word matching. |
| Automatic escalation | BPMN: interrupting timer "Not reviewed in time" (3 min demo) on Faculty Review | The 1-minute reminder still fires first; at 3 minutes the faculty task is cancelled and the case goes to the board with an audit note. |
| Re-check of the earlier peer | `PeerRecheck` | If a new submission matches another student's already-cleared submission, that earlier case is checked again so both reach a reviewer (once per case). |
| Writing-style comparison | `StyleProfile` | Compares with the same student's earlier work (sentence length, vocabulary, function words, punctuation). Reviewers only; does not change the priority. |
| Batch upload | Faculty / board > Batch upload | Files named `RegisterNumber_Name.pdf`; one case per file; files are compared with each other too. |
| Analytics | Faculty / board > Analytics | Priority and outcome mix, time to decision, reminders, auto-escalations, outages, re-checks, flags confirmed by people. |
| Real e-mail | `MailSender` + Mailpit in Docker | Every notice is also e-mailed. Open **http://localhost:8025** to read them. Portal inbox unchanged. |
| CI | `.github/workflows/ci.yml` | Backend tests + benchmark, frontend type-check/tests/build, Docker builds. |

Docker now starts four containers: `app`, `db` (PostgreSQL), `embedder` (port 8001) and `mailpit` (web UI 8025).

## Architecture

```
React portal (frontend/, built into src/main/resources/static)
      │  REST /api/v1/...
Spring Boot app ── job workers ── Camunda 8 SaaS (Zeebe engine, DMN, Tasklist, Operate)
      │                                   │
      ├─ H2 file DB (default) or PostgreSQL: cases, audit, evidence, reviews, notifications
      ├─ data/submissions: extracted document text (Camunda only gets a documentId)
      └─ reference-library/: comparison documents (.pdf/.docx/.txt)          REST connector ── SIS (httpbin.org demo)
```

## Models (src/main/resources/bpmn)

| File | What it is |
|---|---|
| `academic_integrity_pipeline.bpmn` | **Main process** (default). Pools (Student / University) with 6 lanes, message flows, call activities, embedded subprocess, parallel + sequential multi-instance, error/timer boundaries, event-based gateway with appeal message, REST connector |
| `analysis_child.bpmn` | Called by "Analyze Document": parse text → parallel gateway → (parallel multi-instance "Compare with Source" per source ‖ AI heuristics) → verify evidence |
| `notification_child.bpmn` | Called for rejection and outcome notices |
| `ai_academic_integrity.bpmn` | Original process, kept as a fallback (`integrity.process-id: AIAcademicIntegrityProcess`) |
| 6 DMNs | `check_submission_validity`, `calculate_scores` (DRD: 3 input-data boxes and 5 decision tables), `assess_integrity_risk`, `determine_review_route`, `determine_escalation`, `determine_appeal_eligibility` |
| 7 forms | faculty-review (original 3-field form), manual-check, faculty-decision, clarification, evidence-item, board-decision, appeal-review |

## How the plagiarism score is computed (worker measures, DMN scores)

1. Extract text (PDFBox for PDF, built-in parser for DOCX, UTF-8 for TXT); reject empty/scanned/oversized/fake files.
2. Split into words with positions; quotations and the reference list are **not eligible** (allowed content).
3. Slide 5-word windows; a window "matches" if the same 5 words appear in any comparison document.
4. `similarityScore = matchedTokens / eligibleTokens × 100` (DMN `similarity_score`).
5. Reworded sentences: TF-IDF cosine ≥ 0.35 against every source sentence → `paraphraseScore` (DMN `paraphrase_score`).
6. Matched passages without a citation such as `(Sharma, 2021)` or `[3]` → `citationIssueCount`.
7. AI-writing signal: AI-typical phrases + uniform sentence lengths → `aiHeuristicScore` (a heuristic, **not** a trained model).

Measured on the benchmark in this project: exact copy 100%, light edit 64%, medium rewrite 12% verbatim + 70% paraphrase,
quoted+cited 0%, reference-list overlap 0%, unrelated text 0%. Heavy synonym paraphrase is **not** detected (lexical method limit).

## Run (Windows)

1. Put valid Camunda SaaS credentials in `src/main/resources/application.yaml` (Console > cluster > API > client > Spring Boot tab).
2. Create the folder `C:\Users\Public\jtmp` once, then in the project folder run
   `.\mvnw spring-boot:run "-Dspring-boot.run.jvmArguments=-Djdk.net.unixdomain.tmpdir=C:\Users\Public\jtmp"`.
   The log must show `Deployed:` and `Started AcademicIntegrityApplication`. Leave this window open.
3. Open **http://localhost:8080**: landing page, then **Sign in**.
4. Camunda Operate shows process paths, child instances and DMN evaluations; Camunda Tasklist works too.

### Accounts (created on first start; passwords stored as salted PBKDF2 hashes)

| Role | Username / password | Sees |
|---|---|---|
| Student | `asha` / `Student@123` (no history), `rohan` (1 prior offence), `neha` (2) with the same password | Overview, Submit, My submissions, Questions for me, Messages |
| Faculty | `meena` / `Faculty@123` | Review queue (incl. manual verification), All cases, Reference library, Checking service |
| Integrity board | `krao` / `Board@123` | Board decisions, All cases, Reference library, Checking service |

Students can also create their own account. The server enforces roles: a student only ever sees their own cases and questions,
the submitting student's identity comes from the login (not the form), and every decision is recorded under the signed-in name.

### Demo: the analysis service is down, a teacher checks

Faculty or board > **Checking service** > *Simulate an outage*. A student then submits as usual; the `parse-text` worker throws
`ANALYSIS_UNAVAILABLE`, the main process catches it on "Analyze Document" and opens **Manual Verification** for faculty, who
enter the scores; the same DMN rules route the case. *Bring checking back online* ends the outage.

### Token Simulation in Desktop Modeler

Open the `.bpmn` file, press **T** (or the Token Simulation switch), click the play button on the start event. At each gateway the
first outgoing flow is the default path; click the small toggle on a gateway to choose another path. At "Wait for appeal" click
"Appeal received" or the timer to continue.

### Docker (app + PostgreSQL)

Requires Docker Desktop (not installed on the development PC, so the containers have not been built there yet).
`copy .env.example .env`, fill in the values, then `docker compose up --build`. Camunda stays in SaaS. Before building an image,
remove the real secret from `application.yaml` (the environment variables in `.env` override it).

## API

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/v1/submit-file` | multipart: file, studentId, studentName, courseCode, references[] → stores document, creates case, starts process |
| POST | `/api/v1/analyze` | multipart: check a file without storing it; evaluates the DMNs on the cluster |
| POST | `/api/v1/submit` | JSON with pasted text (demo; the word `apidown` simulates an analysis outage) |
| GET | `/api/v1/cases[?studentId=]` · `/api/v1/cases/{id}` | dashboard · tracker with audit timeline, evidence, reviews, notifications |
| POST | `/api/v1/cases/{id}/appeal` | publishes message `APPEAL_SUBMITTED` (correlation key = documentId) |
| GET | `/api/v1/tasks` · POST `/api/v1/tasks/{key}/complete` | custom task inbox (backend holds the Camunda credentials) |
| GET | `/api/v1/documents/{id}/report` · `/api/v1/pool` | evidence report · comparison pool |

## Demo timers (change for production)

Faculty reminder PT1M (non-interrupting) · clarification deadline PT2M (interrupting) · board SLA PT1M → dean · appeal window PT3M.

## Honest limitations

- No login/roles: the portal's role switch is for the demo; there is no authentication.
- AI-writing detection is a heuristic; no trained classifier (needs a licensed labelled dataset and training compute).
- No OCR: scanned PDFs are rejected. Heavy synonym paraphrase is missed.
- Notifications are recorded in the database (`notification_record`), not e-mailed (no SMTP server configured).
- The comparison pool is local (reference-library + earlier submissions), not the internet.
- Database schema is created by Hibernate (`ddl-auto: update`), not by versioned migrations.
