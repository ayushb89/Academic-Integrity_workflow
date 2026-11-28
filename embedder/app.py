"""Sentence-embedding service for Integrity Desk.

POST /embed {"texts": ["...", ...]} -> {"model": ..., "dim": 384, "vectors": [[...], ...]}  (unit length, so dot product = cosine)
GET  /health -> {"status": "UP"}
Model: sentence-transformers/all-MiniLM-L6-v2 via fastembed (ONNX runtime, CPU). Baked into the image at build time.
"""
from fastapi import FastAPI
from pydantic import BaseModel
from fastembed import TextEmbedding
import numpy as np

MODEL = "sentence-transformers/all-MiniLM-L6-v2"
app = FastAPI(title="integrity-embedder")
model = TextEmbedding(MODEL)


class Req(BaseModel):
    texts: list[str]


@app.get("/health")
def health():
    return {"status": "UP", "model": MODEL}


@app.post("/embed")
def embed(req: Req):
    texts = [t[:2000] for t in req.texts][:512]
    vecs = []
    for v in model.embed(texts):
        v = np.asarray(v, dtype=np.float32)
        n = float(np.linalg.norm(v)) or 1.0
        vecs.append((v / n).round(6).tolist())
    return {"model": MODEL, "dim": len(vecs[0]) if vecs else 0, "vectors": vecs}
