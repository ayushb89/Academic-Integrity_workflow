package edu.srmist.academicintegrity.text;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;

/** The only class that touches Apache PDFBox (3.x API). */
final class PdfText {

    private PdfText() {}

    static String extract(byte[] pdfBytes) throws DocumentRejectedException {
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            return new PDFTextStripper().getText(document);
        } catch (IOException e) {
            throw new DocumentRejectedException(
                    "The PDF could not be read (it may be damaged or password protected).");
        }
    }
}
