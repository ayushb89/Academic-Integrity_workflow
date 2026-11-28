package edu.srmist.academicintegrity.store;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Keeps every submission on disk (no database needed for the demo), so the data survives restarts:
 *   data/submissions/DOC-XXXXXXXX.txt         the extracted text
 *   data/submissions/DOC-XXXXXXXX.properties  who/what/when and the final risk level
 *   data/student-history.properties           earlier offences recorded by the (simulated) SIS
 * The Camunda process only carries the documentId, never the document text.
 * To move to PostgreSQL later, only this class has to change.
 */
@Component
public class DocumentStore {

    private static final Logger LOG = Logger.getLogger(DocumentStore.class.getName());

    /** Recorded outcomes that count as an offence: HIGH (old process) or a sanction (new process). */
    private static final java.util.Set<String> OFFENCE_MARKERS = java.util.Set.of("HIGH", "WARNING", "PENALTY");

    private final Path submissionsDir;
    private final Path historyFile;
    private final Map<String, StoredDocument> docs = new ConcurrentHashMap<>();

    public DocumentStore(@Value("${integrity.data-dir:./data}") String dataDir) {
        Path root = Paths.get(dataDir).toAbsolutePath().normalize();
        this.submissionsDir = root.resolve("submissions");
        this.historyFile = root.resolve("student-history.properties");
        try {
            Files.createDirectories(submissionsDir);
            if (!Files.exists(historyFile)) {
                Files.writeString(historyFile,
                        "# Earlier confirmed offences per student (stand-in for the SIS database).\n"
                                + "# Format: studentId=number. Edit this file to change a student's history.\n"
                                + "SRM-2026-005=1\n"
                                + "SRM-2026-006=2\n", StandardCharsets.UTF_8);
            }
            loadAll();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot prepare data folder " + root, e);
        }
        LOG.info("[store] data folder: " + root + " (" + docs.size() + " stored submission(s))");
    }

    public synchronized StoredDocument save(String studentId, String studentName, String courseCode,
                                            String fileName, String text, String sha256) {
        String id = "DOC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        StoredDocument doc = new StoredDocument(id, studentId, studentName, courseCode,
                fileName == null ? "pasted-text.txt" : fileName, Instant.now().toString(), text, null, sha256);
        try {
            Files.writeString(submissionsDir.resolve(id + ".txt"), text, StandardCharsets.UTF_8);
            writeMeta(doc);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot save submission " + id, e);
        }
        docs.put(id, doc);
        return doc;
    }

    /** SHA-256 checksum as hex. */
    public static String sha256(byte[] data) {
        try {
            byte[] h = java.security.MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public Optional<StoredDocument> get(String documentId) {
        return documentId == null ? Optional.empty() : Optional.ofNullable(docs.get(documentId));
    }

    public List<StoredDocument> all() {
        return new ArrayList<>(docs.values());
    }

    /** Called when the case is recorded: remembers the final risk level of this document. */
    public synchronized void recordOutcome(String documentId, String riskLevel) {
        StoredDocument doc = docs.get(documentId);
        if (doc == null || riskLevel == null) return;
        doc.setRiskLevel(riskLevel);
        try {
            writeMeta(doc);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot update submission " + documentId, e);
        }
    }

    /**
     * Prior offences = number from the SIS history file + this student's earlier submissions
     * that ended at risk level HIGH (old process) or with a WARNING/PENALTY sanction (new process). The current document is never counted.
     */
    /** Offences recorded before this system existed (data/student-history.properties, stand-in for the SIS). */
    public int baselineOffences(String studentId) {
        try (Reader r = Files.newBufferedReader(historyFile, StandardCharsets.UTF_8)) {
            Properties p = new Properties();
            p.load(r);
            return Integer.parseInt(p.getProperty(studentId == null ? "" : studentId, "0").trim());
        } catch (IOException | NumberFormatException e) {
            return 0;
        }
    }

    public int priorOffences(String studentId, String excludeDocumentId) {
        int baseline = 0;
        try (Reader r = Files.newBufferedReader(historyFile, StandardCharsets.UTF_8)) {
            Properties p = new Properties();
            p.load(r);
            baseline = Integer.parseInt(p.getProperty(studentId == null ? "" : studentId, "0").trim());
        } catch (IOException | NumberFormatException e) {
            LOG.warning("[store] could not read " + historyFile + ": " + e.getMessage());
        }
        int flagged = 0;
        for (StoredDocument d : docs.values()) {
            if (d.getStudentId() != null && d.getStudentId().equals(studentId)
                    && !d.getId().equals(excludeDocumentId) && d.getRiskLevel() != null && OFFENCE_MARKERS.contains(d.getRiskLevel())) {
                flagged++;
            }
        }
        return baseline + flagged;
    }

    private void writeMeta(StoredDocument d) throws IOException {
        Properties p = new Properties();
        p.setProperty("studentId", nz(d.getStudentId()));
        p.setProperty("studentName", nz(d.getStudentName()));
        p.setProperty("courseCode", nz(d.getCourseCode()));
        p.setProperty("fileName", nz(d.getFileName()));
        p.setProperty("createdAt", nz(d.getCreatedAt()));
        if (d.getRiskLevel() != null) p.setProperty("riskLevel", d.getRiskLevel());
        if (d.getSha256() != null) p.setProperty("sha256", d.getSha256());
        try (Writer w = Files.newBufferedWriter(submissionsDir.resolve(d.getId() + ".properties"), StandardCharsets.UTF_8)) {
            p.store(w, "submission " + d.getId());
        }
    }

    private void loadAll() throws IOException {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(submissionsDir, "*.properties")) {
            for (Path meta : stream) {
                String file = meta.getFileName().toString();
                String id = file.substring(0, file.length() - ".properties".length());
                Path txt = submissionsDir.resolve(id + ".txt");
                if (!Files.exists(txt)) continue;
                Properties p = new Properties();
                try (Reader r = Files.newBufferedReader(meta, StandardCharsets.UTF_8)) {
                    p.load(r);
                }
                docs.put(id, new StoredDocument(id, p.getProperty("studentId"), p.getProperty("studentName"),
                        p.getProperty("courseCode"), p.getProperty("fileName"), p.getProperty("createdAt"),
                        Files.readString(txt, StandardCharsets.UTF_8), p.getProperty("riskLevel"), p.getProperty("sha256")));
            }
        }
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
