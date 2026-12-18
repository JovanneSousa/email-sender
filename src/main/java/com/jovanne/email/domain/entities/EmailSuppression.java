package com.jovanne.email.domain.entities;

import com.jovanne.email.domain.enums.SuppressionReason;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "tb_email_suppressions")
@Getter
@Setter
@NoArgsConstructor
public class EmailSuppression {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "email", nullable = false, unique = true, length = 320)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 40)
    private SuppressionReason reason;

    @Column(name = "details", columnDefinition = "TEXT")
    private String details;

    @Column(name = "source_event_id", length = 150)
    private String sourceEventId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public EmailSuppression(String email, SuppressionReason reason, String details, String sourceEventId, Instant createdAt) {
        this.email = normalizeEmail(email);
        this.reason = reason;
        this.details = details;
        this.sourceEventId = sourceEventId;
        this.createdAt = createdAt;
    }

    public static String normalizeEmail(String rawEmail) {
        return rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
    }
}
