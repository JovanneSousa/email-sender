package com.jovanne.email.infraestructure.data.repositories;

import com.jovanne.email.domain.entities.EmailMessage;
import com.jovanne.email.domain.entities.EmailMessageEvent;
import com.jovanne.email.domain.enums.EmailStatus;
import com.jovanne.email.domain.interfaces.IEmailMessageRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class JpaEmailMessageRepository implements IEmailMessageRepository {

    private final IEmailMessageJpaRepository messageRepository;
    private final IEmailMessageEventJpaRepository eventRepository;

    @Override
    public Optional<EmailMessage> findById(UUID id) {
        return messageRepository.findById(id);
    }

    @Override
    public Optional<EmailMessage> findByEventId(String eventId) {
        return messageRepository.findByEventId(eventId);
    }

    @Override
    public Optional<EmailMessage> findByProviderMessageId(String providerMessageId) {
        return messageRepository.findByProviderMessageId(providerMessageId);
    }

    @Override
    public EmailMessage saveMessage(EmailMessage message) {
        return messageRepository.save(message);
    }

    @Override
    public Page<EmailMessage> findAll(
            EmailStatus status,
            String toEmail,
            String sourceService,
            String eventId,
            Instant startDate,
            Instant endDate,
            Pageable pageable) {
        return messageRepository.findAll(buildSpec(status, toEmail, sourceService, eventId, startDate, endDate), pageable);
    }

    @Override
    public List<EmailMessage> findAllForMetrics(Instant startDate, Instant endDate, String sourceService) {
        return messageRepository.findAll(buildSpec(null, null, sourceService, null, startDate, endDate));
    }

    @Override
    public boolean existsEventByProviderEventId(String providerEventId) {
        return eventRepository.existsByProviderEventId(providerEventId);
    }

    @Override
    public List<EmailMessageEvent> findEventsByMessageId(UUID emailMessageId) {
        return eventRepository.findByEmailMessageIdOrderByOccurredAtAsc(emailMessageId);
    }

    @Override
    public EmailMessageEvent saveEvent(EmailMessageEvent event) {
        return eventRepository.save(event);
    }

    @Override
    public int purgeExpiredBodies(Instant cutoff, Instant now) {
        return messageRepository.purgeExpiredBodies(cutoff, now);
    }

    private static Specification<EmailMessage> buildSpec(
            EmailStatus status,
            String toEmail,
            String sourceService,
            String eventId,
            Instant startDate,
            Instant endDate) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("currentStatus"), status));
            }
            if (toEmail != null && !toEmail.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("toEmail")), "%" + toEmail.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (sourceService != null && !sourceService.isBlank()) {
                predicates.add(cb.equal(root.get("sourceService"), sourceService.trim()));
            }
            if (eventId != null && !eventId.isBlank()) {
                predicates.add(cb.equal(root.get("eventId"), eventId.trim()));
            }
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), endDate));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
