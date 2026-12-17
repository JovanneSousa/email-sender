package com.jovanne.email.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tb_email_events")
@Getter
@Setter
@NoArgsConstructor
public class EmailMessageEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "email_message_id", nullable = false)
    private EmailMessage emailMessage;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;

    @Column(name = "attempt")
    private Integer attempt;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "provider_event_id", length = 150)
    private String providerEventId;

    @Column(name = "raw_payload", columnDefinition = "TEXT")
    private String rawPayload;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    public EmailMessageEvent(
            EmailMessage emailMessage,
            String eventType,
            Integer attempt,
            String errorMessage,
            String providerEventId,
            String rawPayload,
            Instant occurredAt) {
        this.emailMessage = emailMessage;
        this.eventType = eventType;
        this.attempt = attempt;
        this.errorMessage = errorMessage;
        this.providerEventId = providerEventId;
        this.rawPayload = rawPayload;
        this.occurredAt = occurredAt;
    }
}
