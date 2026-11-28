package edu.srmist.academicintegrity.semantic;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Client for the sentence-embedding service (embedder/, MiniLM). Optional: when EMBEDDING_URL is empty or the
 * service does not answer, {@link #embed} returns null and the plagiarism check runs exactly as before
 * (5-word windows + TF-IDF). After a failure it waits 60 s before trying again, so uploads never hang.
 * Vectors are cached by sentence text, so each reference sentence is embedded only once.
 */
@Component
public class EmbeddingClient {
    private static final Logger log = LoggerFactory.getLogger(EmbeddingClient.class);
    private static final int CACHE_LIMIT = 50_000;

    private final String url;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final Map<String, float[]> cache = new LinkedHashMap<>(1024, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, float[]> e) { return size() > CACHE_LIMIT; }
    };
    private volatile long retryAfter = 0;

    public EmbeddingClient(@Value("${integrity.embedding-url:}") String url) {
        this.url = url == null ? "" : url.replaceAll("/+$", "");
        log.info("[embedding] semantic matching {}", this.url.isEmpty() ? "OFF (integrity.embedding-url not set)" : "ON via " + this.url);
    }

    public boolean configured() { return !url.isEmpty(); }

    /** True when configured and not in the 60-second back-off after a failure. */
    public boolean available() { return configured() && System.currentTimeMillis() >= retryAfter; }

    /** Unit-length vectors in the same order as texts, or null if the service is not available. */
    public List<float[]> embed(List<String> texts) {
        if (!available() || texts.isEmpty()) return null;
        List<float[]> out = new ArrayList<>(texts.size());
        List<String> missing = new ArrayList<>();
        synchronized (cache) {
            for (String t : texts) { float[] v = cache.get(t); out.add(v); if (v == null) missing.add(t); }
        }
        if (!missing.isEmpty()) {
            List<float[]> fresh = new ArrayList<>();
            try {
                for (int i = 0; i < missing.size(); i += 256) {
                    List<float[]> part = call(missing.subList(i, Math.min(missing.size(), i + 256)));
                    if (part == null) return null;
                    fresh.addAll(part);
                }
            } catch (Exception e) {
                retryAfter = System.currentTimeMillis() + 60_000;
                log.warn("[embedding] service not reachable ({}); semantic matching paused for 60 s", e.getMessage());
                return null;
            }
            synchronized (cache) { for (int i = 0; i < missing.size(); i++) cache.put(missing.get(i), fresh.get(i)); }
            int f = 0;
            for (int i = 0; i < out.size(); i++) if (out.get(i) == null) out.set(i, fresh.get(f++));
        }
        return out;
    }

    private List<float[]> call(List<String> texts) throws Exception {
        StringBuilder body = new StringBuilder("{\"texts\":[");
        for (int i = 0; i < texts.size(); i++) { if (i > 0) body.append(','); body.append(json(texts.get(i))); }
        body.append("]}");
        HttpRequest req = HttpRequest.newBuilder(URI.create(url + "/embed")).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) throw new IllegalStateException("HTTP " + res.statusCode());
        return parseVectors(res.body());
    }

    public static List<float[]> parseVectors(String s) {
        int i = s.indexOf("\"vectors\"");
        if (i < 0) throw new IllegalStateException("no vectors in response");
        i = s.indexOf('[', i) + 1;                 // outer list
        List<float[]> out = new ArrayList<>();
        while (true) {
            while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == ',')) i++;
            if (i >= s.length() || s.charAt(i) == ']') break;
            int end = s.indexOf(']', i);           // inner list [a,b,c]
            String[] parts = s.substring(i + 1, end).split(",");
            float[] v = new float[parts.length];
            for (int k = 0; k < parts.length; k++) v[k] = Float.parseFloat(parts[k].trim());
            out.add(v);
            i = end + 1;
        }
        return out;
    }

    private static String json(String t) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : t.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n', '\r', '\t' -> b.append(' ');
                default -> { if (c < 0x20) b.append(' '); else b.append(c); }
            }
        }
        return b.append('"').toString();
    }

    public static double dot(float[] a, float[] b) {
        double d = 0;
        for (int i = 0; i < a.length && i < b.length; i++) d += a[i] * b[i];
        return d;
    }
}
