package com.jovanne.email.application.dtos;

import com.jovanne.email.domain.entities.EmailMessageEvent;

import java.time.Instant;
import java.util.UUID;

public record EmailMessageEventDTO(
        UUID id,
        String eventType,
        Integer attempt,
        String errorMessage,
        String providerEventId,
        Instant occurredAt
) {
    public static EmailMessageEventDTO from(EmailMessageEvent event) {
        return new EmailMessageEventDTO(
                event.getId(),
                event.getEventType(),
                event.getAttempt(),
                event.getErrorMessage(),
                event.getProviderEventId(),
                event.getOccurredAt()
        );
    }
}
