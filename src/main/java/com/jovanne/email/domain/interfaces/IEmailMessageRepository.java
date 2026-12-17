package com.jovanne.email.domain.interfaces;

import com.jovanne.email.domain.entities.EmailMessage;
import com.jovanne.email.domain.entities.EmailMessageEvent;

import java.util.Optional;

public interface IEmailMessageRepository {
    Optional<EmailMessage> findByEventId(String eventId);

    Optional<EmailMessage> findByProviderMessageId(String providerMessageId);

    EmailMessage saveMessage(EmailMessage message);

    boolean existsEventByProviderEventId(String providerEventId);

    EmailMessageEvent saveEvent(EmailMessageEvent event);
}
