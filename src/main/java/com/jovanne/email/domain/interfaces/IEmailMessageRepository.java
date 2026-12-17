package com.jovanne.email.domain.interfaces;

import com.jovanne.email.domain.entities.EmailMessage;
import com.jovanne.email.domain.entities.EmailMessageEvent;
import com.jovanne.email.domain.enums.EmailStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IEmailMessageRepository {
    Optional<EmailMessage> findById(UUID id);

    Optional<EmailMessage> findByEventId(String eventId);

    Optional<EmailMessage> findByProviderMessageId(String providerMessageId);

    EmailMessage saveMessage(EmailMessage message);

    Page<EmailMessage> findAll(
            EmailStatus status,
            String toEmail,
            String sourceService,
            String eventId,
            Instant startDate,
            Instant endDate,
            Pageable pageable);

    List<EmailMessage> findAllForMetrics(Instant startDate, Instant endDate, String sourceService);

    boolean existsEventByProviderEventId(String providerEventId);

    List<EmailMessageEvent> findEventsByMessageId(UUID emailMessageId);

    EmailMessageEvent saveEvent(EmailMessageEvent event);

    int purgeExpiredBodies(Instant cutoff, Instant now);
}
