package edu.srmist.academicintegrity.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;

/**
 * Sends plain-text e-mail over SMTP to the Mailpit test server that runs in Docker (no login, no TLS).
 * Optional: if integrity.mail-host is empty it does nothing, and the portal inbox stays the only channel.
 * A failure is logged and never stops the workflow. For a real university server you would switch to
 * spring-boot-starter-mail with TLS and credentials.
 */
@Component
public class MailSender {
    private static final Logger log = LoggerFactory.getLogger(MailSender.class);
    private final String host;
    private final int port;
    private final String from;

    public MailSender(@Value("${integrity.mail-host:}") String host, @Value("${integrity.mail-port:1025}") int port,
                      @Value("${integrity.mail-from:integrity-desk@srmist.test}") String from) {
        this.host = host == null ? "" : host.trim();
        this.port = port;
        this.from = from;
        log.info("[mail] e-mail {}", this.host.isEmpty() ? "OFF (portal inbox only)" : "ON via " + this.host + ":" + port);
    }

    public boolean enabled() { return !host.isEmpty(); }

    /** Returns true if the server accepted the message. */
    public boolean send(String to, String subject, String body) {
        if (!enabled() || to == null || to.isBlank()) return false;
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, port), 3000);
            s.setSoTimeout(5000);
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            OutputStream out = s.getOutputStream();
            expect(in, "220");
            cmd(out, in, "HELO integrity-desk", "250");
            cmd(out, in, "MAIL FROM:<" + from + ">", "250");
            cmd(out, in, "RCPT TO:<" + to + ">", "250");
            cmd(out, in, "DATA", "354");
            String msg = "From: Integrity Desk <" + from + ">\r\nTo: <" + to + ">\r\n"
                    + "Subject: =?UTF-8?B?" + Base64.getEncoder().encodeToString(subject.getBytes(StandardCharsets.UTF_8)) + "?=\r\n"
                    + "Date: " + ZonedDateTime.now().format(DateTimeFormatter.RFC_1123_DATE_TIME) + "\r\n"
                    + "MIME-Version: 1.0\r\nContent-Type: multipart/alternative; boundary=\"" + B + "\"\r\n\r\n"
                    + "--" + B + "\r\nContent-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n"
                    + b64(body) + "\r\n--" + B + "\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n"
                    + b64(html(subject, body)) + "\r\n--" + B + "--\r\n.\r\n";
            out.write(msg.getBytes(StandardCharsets.UTF_8));
            out.flush();
            expect(in, "250");
            cmd(out, in, "QUIT", "221");
            log.info("[mail] sent '{}' to {}", subject, to);
            return true;
        } catch (Exception e) {
            log.warn("[mail] could not send to {}: {}", to, e.getMessage());
            return false;
        }
    }

    private static final String B = "integrity-desk-boundary";

    private static String b64(String text) {
        return Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String esc(String t) {
        return t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** Branded HTML version of the notice: navy header, gold rule, the message, and a portal button. */
    static String html(String subject, String body) {
        String lower = subject.toLowerCase();
        String tone = lower.contains("penalty") || lower.contains("high") || lower.contains("escalat") ? "#B91C1C"
                : lower.contains("warning") || lower.contains("reminder") || lower.contains("review") ? "#9A5B00" : "#15803D";
        StringBuilder paras = new StringBuilder();
        for (String p : body.split("\\n\\s*\\n|\\n")) {
            if (p.isBlank()) continue;
            paras.append("<p style=\"margin:0 0 14px;font-size:15px;line-height:1.6;color:#0F172A\">").append(esc(p.trim())).append("</p>");
        }
        return "<!DOCTYPE html><html><body style=\"margin:0;background:#F7F9FC;font-family:Helvetica,Arial,sans-serif\">"
            + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#F6F7F9;padding:32px 12px\"><tr><td align=\"center\">"
            + "<table role=\"presentation\" width=\"560\" cellpadding=\"0\" cellspacing=\"0\" style=\"max-width:560px;width:100%;background:#FFFFFF;border:1px solid #E2E8F0;border-radius:20px;overflow:hidden\">"
            + "<tr><td style=\"background:#FFFFFF;border-bottom:1px solid #E6E8EC;padding:22px 28px\"><span style=\"display:inline-block;width:26px;height:26px;border-radius:8px;background:#3B5BFF;vertical-align:middle\"></span>"
            + "<span style=\"font-family:Helvetica,Arial,sans-serif;font-weight:bold;font-size:19px;color:#0B1220;vertical-align:middle;margin-left:10px\">Integrity Desk</span>"
            + "<div style=\"font-size:12px;color:#94A3B8;margin-top:6px\">SRM Institute of Science and Technology</div></td></tr>"
            + "<tr><td style=\"padding:28px 28px 8px\"><div style=\"height:3px;width:44px;background:" + tone + ";border-radius:2px;margin-bottom:16px\"></div>"
            + "<h1 style=\"font-family:Helvetica,Arial,sans-serif;font-weight:bold;letter-spacing:-0.5px;font-size:24px;line-height:1.25;color:#0F172A;margin:0 0 18px\">" + esc(subject) + "</h1>"
            + paras + "</td></tr>"
            + "<tr><td style=\"padding:4px 28px 28px\"><a href=\"http://localhost:8080/#/login\" style=\"display:inline-block;background:#0B1220;color:#FFFFFF;text-decoration:none;font-weight:bold;font-size:14px;padding:12px 22px;border-radius:999px\">Open Integrity Desk</a></td></tr>"
            + "<tr><td style=\"border-top:1px solid #E2E8F0;padding:16px 28px;font-size:12px;line-height:1.5;color:#64748B\">"
            + "This notice was sent automatically by the academic integrity workflow. Every decision is made by a faculty member or the integrity board, and students can appeal from the portal.</td></tr>"
            + "</table></td></tr></table></body></html>";
    }

    private static void cmd(OutputStream out, BufferedReader in, String line, String code) throws Exception {
        out.write((line + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
        expect(in, code);
    }

    private static void expect(BufferedReader in, String code) throws Exception {
        String line;
        do { line = in.readLine(); if (line == null) throw new IllegalStateException("connection closed"); }
        while (line.length() > 3 && line.charAt(3) == '-');      // multi-line reply
        if (!line.startsWith(code)) throw new IllegalStateException("SMTP: expected " + code + " got " + line);
    }
}
