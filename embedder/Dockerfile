# Sentence-embedding service (MiniLM, ONNX). Model is downloaded at build time so the container works offline.
FROM python:3.11-slim
ENV PIP_NO_CACHE_DIR=1 FASTEMBED_CACHE_PATH=/models PYTHONUNBUFFERED=1
RUN pip install "fastembed>=0.4" "fastapi>=0.110" "uvicorn>=0.29"
RUN python -c "from fastembed import TextEmbedding; list(TextEmbedding('sentence-transformers/all-MiniLM-L6-v2').embed(['warm up']))"
COPY app.py /app/app.py
COPY evaluate.py /app/evaluate.py
EXPOSE 8000
HEALTHCHECK --interval=15s --timeout=5s --retries=10 CMD python -c "import urllib.request;urllib.request.urlopen('http://localhost:8000/health')"
CMD ["uvicorn", "app:app", "--host", "0.0.0.0", "--port", "8000", "--app-dir", "/app"]
