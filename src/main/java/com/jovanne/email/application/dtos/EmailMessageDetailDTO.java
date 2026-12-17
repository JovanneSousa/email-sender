package com.jovanne.email.application.dtos;

import com.jovanne.email.domain.entities.EmailMessage;
import com.jovanne.email.domain.entities.EmailMessageEvent;
import com.jovanne.email.domain.enums.EmailStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EmailMessageDetailDTO(
        UUID id,
        String eventId,
        String schemaVersion,
        String sourceService,
        String toEmail,
        String subject,
        String fromName,
        String replyTo,
        String htmlBody,
        String textBody,
        boolean sensitive,
        String provider,
        String providerMessageId,
        EmailStatus currentStatus,
        Integer attemptCount,
        String lastError,
        Instant createdAt,
        Instant updatedAt,
        List<EmailMessageEventDTO> events
) {
    public static EmailMessageDetailDTO from(EmailMessage msg, List<EmailMessageEvent> events) {
        // Masking defensivo: nunca expor corpo de e-mails sensíveis
        String safeHtml = msg.isSensitive() ? null : msg.getHtmlBody();
        String safeText = msg.isSensitive() ? null : msg.getTextBody();
        return new EmailMessageDetailDTO(
                msg.getId(),
                msg.getEventId(),
                msg.getSchemaVersion(),
                msg.getSourceService(),
                msg.getToEmail(),
                msg.getSubject(),
                msg.getFromName(),
                msg.getReplyTo(),
                safeHtml,
                safeText,
                msg.isSensitive(),
                msg.getProvider(),
                msg.getProviderMessageId(),
                msg.getCurrentStatus(),
                msg.getAttemptCount(),
                msg.getLastError(),
                msg.getCreatedAt(),
                msg.getUpdatedAt(),
                events.stream().map(EmailMessageEventDTO::from).toList()
        );
    }
}
