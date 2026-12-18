package com.jovanne.email.infraestructure.data.repositories;

import com.jovanne.email.domain.entities.EmailMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IEmailMessageJpaRepository extends JpaRepository<EmailMessage, UUID>, JpaSpecificationExecutor<EmailMessage> {
    Optional<EmailMessage> findByEventId(String eventId);

    Optional<EmailMessage> findByProviderMessageId(String providerMessageId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE EmailMessage m
               SET m.htmlBody = null,
                   m.textBody = null,
                   m.updatedAt = :now
             WHERE m.createdAt < :cutoff
               AND (m.htmlBody IS NOT NULL OR m.textBody IS NOT NULL)
            """)
    int purgeExpiredBodies(@Param("cutoff") Instant cutoff, @Param("now") Instant now);
}
