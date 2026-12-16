package com.jovanne.email.infraestructure.consumer.config;

import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.interfaces.IEmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.IntegrationMessageHeaderAccessor;
import org.springframework.messaging.Message;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

@Configuration
@RequiredArgsConstructor
public class EmailStreamConsumer {

    private final IEmailService service;

    @Bean
    public Consumer<Message<EmailEvent>> processEmail() {
        return message -> {
            EmailEvent event = message.getPayload();

            int attempt = Optional.ofNullable(
                    message.getHeaders().get(IntegrationMessageHeaderAccessor.DELIVERY_ATTEMPT, AtomicInteger.class))
                    .map(AtomicInteger::get)
                    .orElse(1);

            int retryCount = Math.max(0, attempt - 1);
            service.send(event, retryCount);
        };
    }
}
