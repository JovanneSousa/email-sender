package com.jovanne.email.infraestructure.consumer.config;

import com.jovanne.email.application.services.EmailLogService;
import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.exceptions.NonRetryableEmailException;
import com.jovanne.email.domain.interfaces.IEmailService;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.IntegrationMessageHeaderAccessor;
import org.springframework.messaging.Message;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

@Slf4j
@Configuration
public class EmailStreamConsumer {

    private static final String MDC_EVENT_ID = "eventId";
    private static final String MDC_PROVIDER = "provider";
    private static final String MDC_ATTEMPT = "attempt";

    private final IEmailService service;
    private final EmailLogService emailLogService;
    private final int totalAttempts;
    private final String mailProvider;

    public EmailStreamConsumer(
            IEmailService service,
            EmailLogService emailLogService,
            @Value("${spring.cloud.stream.bindings.processEmail-in-0.consumer.max-attempts:3}") int maxRetries,
            @Value("${mail.provider:unknown}") String mailProvider) {
        this.service = service;
        this.emailLogService = emailLogService;
        this.totalAttempts = Math.max(1, maxRetries + 1);
        this.mailProvider = mailProvider;
    }

    @Bean
    public Consumer<Message<EmailEvent>> processEmail() {
        return message -> {
            EmailEvent event = message.getPayload();

            int attempt = Optional.ofNullable(
                    message.getHeaders().get(IntegrationMessageHeaderAccessor.DELIVERY_ATTEMPT, AtomicInteger.class))
                    .map(AtomicInteger::get)
                    .orElse(1);

            MDC.put(MDC_EVENT_ID, event != null && event.eventId() != null ? event.eventId() : "null");
            MDC.put(MDC_PROVIDER, mailProvider);
            MDC.put(MDC_ATTEMPT, String.valueOf(attempt));

            try {
                validatePayload(event, attempt);

                boolean isFinalAttempt = attempt >= totalAttempts;
                service.send(event, attempt, isFinalAttempt);
            } finally {
                MDC.remove(MDC_EVENT_ID);
                MDC.remove(MDC_PROVIDER);
                MDC.remove(MDC_ATTEMPT);
            }
        };
    }

    private void validatePayload(EmailEvent event, int attempt) {
        if (event == null) {
            NonRetryableEmailException ex = new NonRetryableEmailException("Payload EmailEvent nulo.");
            log.error("Mensagem inválida recebida no consumer (sem retry) | attempt={}", attempt, ex);
            throw ex;
        }
        if (event.to() == null || event.to().isBlank()) {
            NonRetryableEmailException ex = new NonRetryableEmailException("Destinatário (to) obrigatório não informado.");
            log.error("Payload inválido (sem retry) | eventId={} | attempt={}", event.eventId(), attempt, ex);
            emailLogService.logFailure(event, attempt, true, ex);
            throw ex;
        }
        if (event.subject() == null || event.subject().isBlank()) {
            NonRetryableEmailException ex = new NonRetryableEmailException("Assunto (subject) obrigatório não informado.");
            log.error("Payload inválido (sem retry) | eventId={} | to={} | attempt={}", event.eventId(), event.to(), attempt, ex);
            emailLogService.logFailure(event, attempt, true, ex);
            throw ex;
        }
    }
}
