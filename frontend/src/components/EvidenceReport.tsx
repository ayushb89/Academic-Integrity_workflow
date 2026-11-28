import type { Decisions, Measurements, Span, Style } from "../api/client";
import MarkedScript from "./MarkedScript";
import { Alert, Badge } from "./ui";

const pct = (a: number, b: number) => (b > 0 ? Math.round((100 * a) / b) : 0);

/** Plain-language findings, the marked text, then how each number was computed. DMN scores only when the cluster returned them. */
export default function EvidenceReport({ m, decisions, sha, text, spans, style }:
  { m: Measurements; decisions?: Decisions | null; sha?: string | null; text?: string; spans?: Span[]; style?: Style }) {
  let scores: { similarityScore: number; paraphraseScore: number; aiHeuristicScore: number } | null = null;
  let risk: { riskLevel: string } | null = null;
  try {
    if (decisions?.calculate_scores) scores = JSON.parse(decisions.calculate_scores);
    if (decisions?.assess_integrity_risk) risk = JSON.parse(decisions.assess_integrity_risk);
  } catch { /* leave empty */ }
  const copied = pct(m.matchedTokens, m.eligibleTokens);
  return (
    <div className="grid gap-8">
      {m.comparisonWarning && <Alert kind="warn">{m.comparisonWarning}</Alert>}
      {decisions?.error && <Alert kind="warn">The decision rules could not be reached on Camunda, so no review priority is shown. The measurements below are still real.</Alert>}

      <div className="grid gap-6 md:grid-cols-[auto_1fr] md:items-start">
        <div className="md:pr-8 md:border-r md:border-rule">
          <p className="font-display text-6xl font-bold leading-none tabular-nums text-brand">{scores ? scores.similarityScore : copied}<span className="text-3xl">%</span></p>
          <p className="mt-2 max-w-[16rem] text-sm text-muted">of the student's own words appear word for word in another document</p>
        </div>
        <dl className="grid gap-x-8 gap-y-3 sm:grid-cols-2">
          {risk && <div><dt className="text-sm text-muted">Review priority (decision rules)</dt><dd><Badge value={risk.riskLevel} /></dd></div>}
          <div><dt className="text-sm text-muted">Reworded from a source</dt><dd className="font-bold tabular-nums">{scores ? scores.paraphraseScore : pct(m.paraphraseTokens, m.eligibleTokens)}% ({m.paraphraseSentences} sentences)</dd></div>
          <div><dt className="text-sm text-muted">Matched passages without a citation</dt><dd className="font-bold tabular-nums">{m.citationIssueCount}</dd></div>
          <div><dt className="text-sm text-muted">Documents compared against</dt><dd className="font-bold tabular-nums">{m.poolSize}</dd></div>
          {scores && <div><dt className="text-sm text-muted">AI-writing signal (weak, not proof)</dt><dd className="font-bold tabular-nums">{scores.aiHeuristicScore} / 95</dd></div>}
          <div><dt className="text-sm text-muted">Closest source</dt><dd className="font-bold">{m.bestMatchSource === "none" ? "None" : m.bestMatchSource}</dd></div>
        </dl>
      </div>

      {style && (
        <div className={`rounded-lg border px-4 py-3 text-sm ${style.styleShift != null && style.styleShift >= 35 ? "border-[#EBD3A8] bg-[#FDF6EA]" : "border-rule bg-desk/50"}`}>
          <p className="font-semibold">Writing style compared with this student's earlier work{style.styleShift != null && <span className="tnum">: change {style.styleShift} / 100</span>}</p>
          <p className="text-muted">{style.styleNote}{style.styleBaselineDocs > 0 && ` Based on ${style.styleBaselineDocs} earlier submission${style.styleBaselineDocs > 1 ? "s" : ""}.`} Shown to reviewers only; it does not change the priority.</p>
          {style.styleChanges && style.styleChanges.length > 0 && <ul className="mt-1 list-disc pl-5 text-muted">{style.styleChanges.map(c => <li key={c}>{c}</li>)}</ul>}
        </div>
      )}

      {text != null && spans != null
        ? <MarkedScript text={text} spans={spans} />
        : <p className="text-muted">The highlighted text appears after the report loads.</p>}

      <details className="text-sm">
        <summary className="cursor-pointer font-semibold text-brand">How these numbers were computed</summary>
        <table className="mt-3 w-full max-w-3xl text-left">
          <tbody className="[&_td]:border-b [&_td]:border-rule [&_td]:py-1.5 [&_td]:pl-4 [&_th]:border-b [&_th]:border-rule [&_th]:py-1.5 [&_th]:font-normal [&_th]:text-muted">
            <tr><th>Words in the document</th><td>{m.wordCount}</td></tr>
            <tr><th>Student's own words (counted)</th><td>{m.eligibleTokens}, after leaving out {m.quotedTokens} quoted and {m.bibliographyTokens} reference-list words</td></tr>
            <tr><th>Own words inside a matching {m.shingleSize}-word window</th><td>{m.matchedTokens}, which is {copied}%</td></tr>
            <tr><th>Matching windows</th><td>{m.matchedWindows} of {m.totalWindows}</td></tr>
            <tr><th>Own words in reworded sentences</th><td>{m.paraphraseTokens}, which is {pct(m.paraphraseTokens, m.eligibleTokens)}%</td></tr>
            <tr><th>AI-typical phrases found</th><td>{m.phraseHits}{m.aiPhrasesFound?.length ? ` (${m.aiPhrasesFound.join(", ")})` : ""}</td></tr>
            <tr><th>Sentences, average length, variation</th><td>{m.sentenceCount}, {Number(m.avgSentenceLength).toFixed(1)} words, {Number(m.lengthVariation).toFixed(2)}</td></tr>
            <tr><th>Meaning-based matching (sentence embeddings)</th><td>{m.semanticCheck === "ON" ? `On: ${m.semanticSentences ?? 0} sentence(s) with the same meaning as a source` : m.semanticCheck === "UNAVAILABLE" ? "Service not reachable for this check (word matching still applied)" : "Off"}</td></tr>
            <tr><th>Enough evidence to decide automatically</th><td>{m.evidenceComplete ? "Yes" : "No, a person must check"}</td></tr>
            {sha && <tr><th>File fingerprint (SHA-256)</th><td className="break-all">{sha}</td></tr>}
          </tbody>
        </table>
      </details>
    </div>
  );
}
