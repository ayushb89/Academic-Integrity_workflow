# Plagiarism detection benchmark

Labelled essays in `src/test/resources/benchmark` (tuning: 6 topics, held-out: 4 topics never used for tuning).
For every topic the test builds 7 kinds of copies and 3 kinds of honest work, and flags a document when the DMN
would send it to a person (copied >= 5% or reworded >= 20%). Reproduce: `mvnw test` (word methods) and
`set EMBEDDING_URL=http://localhost:8001 && mvnw test` with the embedder container running (meaning-based method).

## Document level (does the case reach a reviewer?)

| Set | Method | Copies caught (recall) | False alarms | Precision |
|---|---|---|---|---|
| Tuning | 5-word windows + TF-IDF | 42 / 42 (100%) | 0 / 18 | 100% |
| Held-out | 5-word windows + TF-IDF | 27 / 28 (96.4%) | 0 / 12 | 100% |
| Tuning, heavy paraphrase only | windows + TF-IDF | 6 / 6 | 0 / 18 | 100% |
| Tuning, heavy paraphrase only | **+ sentence embeddings (MiniLM)** | 6 / 6 | 0 / 18 | 100% |
| Held-out, heavy paraphrase only | windows + TF-IDF | 3 / 4 | 0 / 12 | 100% |
| Held-out, heavy paraphrase only | **+ sentence embeddings (MiniLM)** | **4 / 4** | 0 / 12 | 100% |

With embeddings the held-out set becomes 28 / 28 copies caught with 0 / 12 false alarms.

## Sentence level (choosing the embedding threshold)

Highest cosine similarity of each sentence to any source sentence (`embedder/evaluate.py`):

| Group | Range |
|---|---|
| Original essays on the same topics (54 sentences) | 0.08 to 0.45 |
| Heavily reworded copies (40 sentences) | 0.48 to 0.93, most 0.65 to 0.93 |

Threshold set to **0.72**. 0.65 was tried first, but in live use two different students essays with the same template phrasing ("For our project we looked at...") reached 0.67, so the cutoff was raised; every heavy paraphrase in the benchmark still has at least one sentence above 0.72.

## Kinds of documents

Copies: exact, one copied sentence inside an original essay, light edit (synonyms, dropped words), sentences reordered,
sentences merged, mixed from two sources, heavy human paraphrase.
Honest work: quotation with citation, source text inside the reference list, original essay on the same topic.

## Limits

Small benchmark (10 topics, 70 copies, 30 honest documents). Synthetic copies are generated from the sources; heavy
paraphrases are human-written. A larger, real-world labelled set is the next step before trusting these numbers broadly.
