package com.jovanne.email.infraestructure.data.repositories;

import com.jovanne.email.domain.entities.EmailMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface IEmailMessageJpaRepository extends JpaRepository<EmailMessage, UUID> {
    Optional<EmailMessage> findByEventId(String eventId);

    Optional<EmailMessage> findByProviderMessageId(String providerMessageId);
}
