"""Threshold study: max sentence cosine (MiniLM) of benchmark essays vs their sources.
Usage inside the container: python /app/evaluate.py /bench   (bench = src/test/resources/benchmark)"""
import sys, os, re, glob, json
import numpy as np
from fastembed import TextEmbedding
m = TextEmbedding("sentence-transformers/all-MiniLM-L6-v2")
split = re.compile(r"(?<=[.!?])\s+|\n+")
def sents(t): return [s.strip() for s in split.split(t) if len(s.split()) >= 6]
def emb(xs):
    v = np.array(list(m.embed(xs)), dtype=np.float32); return v / np.linalg.norm(v, axis=1, keepdims=True)
out = {}
for setname in ["tuning", "heldout"]:
    base = os.path.join(sys.argv[1], setname)
    src = []
    for f in glob.glob(os.path.join(base, "sources", "*.txt")): src += sents(open(f, encoding="utf-8").read())
    S = emb(src)
    for kind in ["heavy", "innocent"]:
        rows = []
        for f in sorted(glob.glob(os.path.join(base, kind, "*.txt"))):
            ss = sents(open(f, encoding="utf-8").read())
            if not ss: continue
            sims = (emb(ss) @ S.T).max(axis=1)
            rows.append({"file": os.path.basename(f), "n": len(ss), "sims": [round(float(x), 3) for x in sims]})
        out[f"{setname}/{kind}"] = rows
json.dump(out, sys.stdout)
