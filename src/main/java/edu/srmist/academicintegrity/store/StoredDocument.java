package edu.srmist.academicintegrity.store;

/** One submitted document and the facts we remember about it. */
public class StoredDocument {
    private final String id;
    private final String studentId;
    private final String studentName;
    private final String courseCode;
    private final String fileName;
    private final String createdAt;
    private final String text;
    private final String sha256;
    private volatile String riskLevel; // null until the case reaches "Record in SIS"

    public StoredDocument(String id, String studentId, String studentName, String courseCode,
                          String fileName, String createdAt, String text, String riskLevel, String sha256) {
        this.id = id;
        this.studentId = studentId;
        this.studentName = studentName;
        this.courseCode = courseCode;
        this.fileName = fileName;
        this.createdAt = createdAt;
        this.text = text;
        this.riskLevel = riskLevel;
        this.sha256 = sha256;
    }

    public String getId() { return id; }
    public String getStudentId() { return studentId; }
    public String getStudentName() { return studentName; }
    public String getCourseCode() { return courseCode; }
    public String getFileName() { return fileName; }
    public String getCreatedAt() { return createdAt; }
    public String getText() { return text; }
    /** SHA-256 of the uploaded file (or of the pasted text): proves which exact file was checked. */
    public String getSha256() { return sha256; }
    public String getRiskLevel() { return riskLevel; }
    void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }
}
