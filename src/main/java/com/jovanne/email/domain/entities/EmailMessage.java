package com.jovanne.email.domain.entities;

import com.jovanne.email.domain.enums.EmailStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tb_email_messages")
@Getter
@Setter
@NoArgsConstructor
public class EmailMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "event_id", nullable = false, unique = true, length = 100)
    private String eventId;

    @Column(name = "schema_version", nullable = false, length = 20)
    private String schemaVersion;

    @Column(name = "source_service", nullable = false, length = 100)
    private String sourceService;

    @Column(name = "to_email", nullable = false, length = 320)
    private String toEmail;

    @Column(name = "subject", nullable = false, length = 500)
    private String subject;

    @Column(name = "html_body", columnDefinition = "TEXT")
    private String htmlBody;

    @Column(name = "text_body", columnDefinition = "TEXT")
    private String textBody;

    @Column(name = "from_name", length = 200)
    private String fromName;

    @Column(name = "reply_to", length = 320)
    private String replyTo;

    @Column(name = "sensitive", nullable = false)
    private boolean sensitive;

    @Column(name = "provider", nullable = false, length = 50)
    private String provider;

    @Column(name = "provider_message_id", length = 150)
    private String providerMessageId;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_status", nullable = false, length = 30)
    private EmailStatus currentStatus;

    @Column(name = "attempt_count", nullable = false)
    private Integer attemptCount;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static EmailMessage fromEvent(EmailEvent event, String provider, EmailStatus status, int attempt, Instant now) {
        EmailMessage message = new EmailMessage();
        message.setEventId(event.eventId());
        message.setSchemaVersion(event.schemaVersion() != null ? event.schemaVersion() : "1.0");
        message.setSourceService(event.sourceService() != null ? event.sourceService() : "unknown");
        message.setToEmail(event.to() != null ? event.to() : "");
        message.setSubject(event.subject() != null ? event.subject() : "");
        message.setSensitive(event.sensitive());
        // Proteção LGPD: nunca persiste o corpo de e-mails sensíveis (ex.: reset de senha, OTP)
        if (!event.sensitive()) {
            message.setHtmlBody(event.htmlBody());
            message.setTextBody(event.textBody());
        }
        message.setFromName(event.fromName());
        message.setReplyTo(event.replyTo());
        message.setProvider(provider);
        message.setCurrentStatus(status);
        message.setAttemptCount(attempt);
        message.setCreatedAt(now);
        message.setUpdatedAt(now);
        return message;
    }
}
