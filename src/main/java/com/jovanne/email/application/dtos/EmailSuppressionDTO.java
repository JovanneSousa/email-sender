package com.jovanne.email.application.dtos;

import com.jovanne.email.domain.entities.EmailSuppression;
import com.jovanne.email.domain.enums.SuppressionReason;

import java.time.Instant;
import java.util.UUID;

public record EmailSuppressionDTO(
        UUID id,
        String email,
        SuppressionReason reason,
        String details,
        String sourceEventId,
        Instant createdAt
) {
    public static EmailSuppressionDTO from(EmailSuppression entity) {
        return new EmailSuppressionDTO(
                entity.getId(),
                entity.getEmail(),
                entity.getReason(),
                entity.getDetails(),
                entity.getSourceEventId(),
                entity.getCreatedAt()
        );
    }
}
