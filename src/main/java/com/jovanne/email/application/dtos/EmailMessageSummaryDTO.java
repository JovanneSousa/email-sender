package com.jovanne.email.application.dtos;

import com.jovanne.email.domain.entities.EmailMessage;
import com.jovanne.email.domain.enums.EmailStatus;

import java.time.Instant;
import java.util.UUID;

public record EmailMessageSummaryDTO(
        UUID id,
        String eventId,
        String sourceService,
        String toEmail,
        String subject,
        boolean sensitive,
        String provider,
        String providerMessageId,
        EmailStatus currentStatus,
        Integer attemptCount,
        String lastError,
        Instant createdAt,
        Instant updatedAt
) {
    public static EmailMessageSummaryDTO from(EmailMessage msg) {
        return new EmailMessageSummaryDTO(
                msg.getId(),
                msg.getEventId(),
                msg.getSourceService(),
                msg.getToEmail(),
                msg.getSubject(),
                msg.isSensitive(),
                msg.getProvider(),
                msg.getProviderMessageId(),
                msg.getCurrentStatus(),
                msg.getAttemptCount(),
                msg.getLastError(),
                msg.getCreatedAt(),
                msg.getUpdatedAt()
        );
    }
}
