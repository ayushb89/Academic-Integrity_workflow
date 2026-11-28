package edu.srmist.academicintegrity.text;

/** Thrown when an uploaded file cannot be used; the message is safe to show to the user. */
public class DocumentRejectedException extends Exception {
    public DocumentRejectedException(String message) {
        super(message);
    }
}
