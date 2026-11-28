package edu.srmist.academicintegrity.text;

import org.w3c.dom.Node;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Turns an uploaded file into plain text. Supports .txt, .docx and .pdf.
 * Every check here protects the pipeline from bad uploads (wrong type, empty, scanned image,
 * oversized, malicious XML).
 */
public final class TextExtractor {

    /** A document with fewer words than this cannot be compared meaningfully. */
    public static final int MIN_WORDS = 20;
    public static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final long MAX_UNZIPPED_BYTES = 30L * 1024 * 1024;
    private static final String W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

    private TextExtractor() {}

    public static String extract(String fileName, byte[] data) throws DocumentRejectedException {
        if (data == null || data.length == 0) {
            throw new DocumentRejectedException("The file is empty.");
        }
        if (data.length > MAX_FILE_BYTES) {
            throw new DocumentRejectedException("The file is larger than 10 MB.");
        }
        String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        String text;
        if (name.endsWith(".txt")) {
            text = new String(data, StandardCharsets.UTF_8);
            if (text.startsWith("﻿")) text = text.substring(1);
        } else if (name.endsWith(".docx")) {
            requireMagic(data, 'P', 'K', "The file is not a real Word (.docx) document.");
            text = docxText(data);
        } else if (name.endsWith(".pdf")) {
            requireMagic(data, '%', 'P', "The file is not a real PDF document.");
            text = PdfText.extract(data);
        } else {
            throw new DocumentRejectedException(
                    "Unsupported file type. Please upload a .pdf, .docx or .txt file.");
        }
        text = text.replace('\u0000', ' ');
        if (TextTools.tokens(text).size() < MIN_WORDS) {
            throw new DocumentRejectedException("No readable text found (fewer than " + MIN_WORDS
                    + " words). Scanned-image PDFs are not supported.");
        }
        return text;
    }

    private static void requireMagic(byte[] data, char a, char b, String message) throws DocumentRejectedException {
        if (data.length < 2 || data[0] != (byte) a || data[1] != (byte) b) {
            throw new DocumentRejectedException(message);
        }
    }

    private static String docxText(byte[] data) throws DocumentRejectedException {
        byte[] xml = null;
        try (ZipInputStream zin = new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry entry;
            while ((entry = zin.getNextEntry()) != null) {
                if ("word/document.xml".equals(entry.getName())) {
                    xml = readLimited(zin, MAX_UNZIPPED_BYTES);
                    break;
                }
            }
        } catch (IOException e) {
            throw new DocumentRejectedException("The Word file is damaged or unreadable.");
        }
        if (xml == null) {
            throw new DocumentRejectedException("The file is not a valid Word (.docx) document.");
        }
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            // Uploaded XML is untrusted: forbid DOCTYPE/entities (XXE and "billion laughs" attacks).
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            javax.xml.parsers.DocumentBuilder builder = f.newDocumentBuilder();
            builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler()); // silent; fatal errors still throw
            org.w3c.dom.Document doc = builder.parse(new ByteArrayInputStream(xml));
            StringBuilder sb = new StringBuilder();
            walk(doc.getDocumentElement(), sb);
            return sb.toString();
        } catch (Exception e) {
            throw new DocumentRejectedException("The Word file could not be read.");
        }
    }

    /** Collects w:t text in document order; every paragraph (w:p) ends with a line break. */
    private static void walk(Node node, StringBuilder sb) {
        for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child.getNodeType() != Node.ELEMENT_NODE || !W_NS.equals(child.getNamespaceURI())) continue;
            String local = child.getLocalName();
            if ("t".equals(local)) {
                sb.append(child.getTextContent());
            } else if ("tab".equals(local)) {
                sb.append('\t');
            } else if ("br".equals(local) || "cr".equals(local)) {
                sb.append('\n');
            } else {
                walk(child, sb);
                if ("p".equals(local)) sb.append('\n');
            }
        }
    }

    private static byte[] readLimited(InputStream in, long limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > limit) throw new IOException("Unzipped content is too large");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }
}
