package com.webris.ris.service;

import com.webris.ris.entity.EmailLog;
import com.webris.ris.repository.EmailLogRepository;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sends emails from hello@labnexa.in. Nothing here can break the action that triggered it:
 * emails go out after the database change is saved, on a background thread, and every
 * attempt (sent, failed, or skipped because SMTP is not set) is written to the email log.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MailService {

    public record Attachment(String filename, byte[] data, String contentType) {}

    private final ObjectProvider<JavaMailSender> senderProvider;
    private final EmailLogRepository logRepository;
    private final ExecutorService pool = Executors.newFixedThreadPool(2);

    @Value("${app.mail.from:hello@labnexa.in}")
    private String from;
    @Value("${app.mail.from-name:LabNexa}")
    private String fromName;
    @Value("${app.mail.bcc:}")
    private String bcc;

    public boolean configured() {
        return senderProvider.getIfAvailable() != null;
    }

    /** Queue an email to go out once the current transaction commits (or now, outside one). */
    public void sendAfterCommit(String type, Long centerId, Collection<String> to, String subject, String html,
                                List<Attachment> attachments) {
        List<String> recipients = new LinkedHashSet<>(to.stream()
                .filter(a -> a != null && a.contains("@")).map(String::trim).toList()).stream().toList();
        if (recipients.isEmpty()) return;
        Runnable job = () -> pool.submit(() -> send(type, centerId, recipients, subject, html, attachments));
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    job.run();
                }
            });
        } else {
            job.run();
        }
    }

    private void send(String type, Long centerId, List<String> to, String subject, String html, List<Attachment> attachments) {
        String toLine = String.join(", ", to);
        JavaMailSender sender = senderProvider.getIfAvailable();
        if (sender == null) {
            log.info("Email not set up; skipped '{}' to {}", subject, toLine);
            record(type, centerId, toLine, subject, "SKIPPED", "SMTP is not configured");
            return;
        }
        try {
            MimeMessage msg = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(msg, attachments != null && !attachments.isEmpty(), "UTF-8");
            h.setFrom(from, fromName);
            h.setReplyTo(from);
            h.setTo(to.toArray(String[]::new));
            if (bcc != null && !bcc.isBlank()) h.setBcc(bcc.trim());
            h.setSubject(subject);
            h.setText(EmailTemplates.plainText(html), html);
            if (attachments != null) {
                for (Attachment a : attachments) {
                    h.addAttachment(a.filename(), new ByteArrayResource(a.data()), a.contentType());
                }
            }
            sender.send(msg);
            record(type, centerId, toLine, subject, "SENT", null);
            log.info("Email '{}' sent to {}", subject, toLine);
        } catch (Exception e) {
            log.error("Email '{}' to {} failed: {}", subject, toLine, e.getMessage());
            record(type, centerId, toLine, subject, "FAILED", e.getMessage());
        }
    }

    private void record(String type, Long centerId, String to, String subject, String status, String error) {
        try {
            logRepository.save(EmailLog.builder().type(type).centerId(centerId)
                    .to(to.length() > 500 ? to.substring(0, 500) : to)
                    .subject(subject.length() > 300 ? subject.substring(0, 300) : subject)
                    .status(status)
                    .error(error != null && error.length() > 500 ? error.substring(0, 500) : error)
                    .build());
        } catch (Exception e) {
            log.warn("Could not write email log: {}", e.getMessage());
        }
    }
}
