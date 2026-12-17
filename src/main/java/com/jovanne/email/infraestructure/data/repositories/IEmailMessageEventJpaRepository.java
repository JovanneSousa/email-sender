package com.jovanne.email.infraestructure.data.repositories;

import com.jovanne.email.domain.entities.EmailMessageEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface IEmailMessageEventJpaRepository extends JpaRepository<EmailMessageEvent, UUID> {
    boolean existsByProviderEventId(String providerEventId);

    List<EmailMessageEvent> findByEmailMessageIdOrderByOccurredAtAsc(UUID emailMessageId);
}
