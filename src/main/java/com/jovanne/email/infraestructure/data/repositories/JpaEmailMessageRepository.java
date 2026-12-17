package com.jovanne.email.infraestructure.data.repositories;

import com.jovanne.email.domain.entities.EmailMessage;
import com.jovanne.email.domain.entities.EmailMessageEvent;
import com.jovanne.email.domain.interfaces.IEmailMessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class JpaEmailMessageRepository implements IEmailMessageRepository {

    private final IEmailMessageJpaRepository messageRepository;
    private final IEmailMessageEventJpaRepository eventRepository;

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
    public boolean existsEventByProviderEventId(String providerEventId) {
        return eventRepository.existsByProviderEventId(providerEventId);
    }

    @Override
    public EmailMessageEvent saveEvent(EmailMessageEvent event) {
        return eventRepository.save(event);
    }
}
