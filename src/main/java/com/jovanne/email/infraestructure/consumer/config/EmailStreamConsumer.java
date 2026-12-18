package com.jovanne.email.infraestructure.consumer.config;

import com.jovanne.email.application.services.EmailLogService;
import com.jovanne.email.application.services.EmailSuppressionService;
import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.exceptions.NonRetryableEmailException;
import com.jovanne.email.domain.interfaces.IEmailService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.IntegrationMessageHeaderAccessor;
import org.springframework.messaging.Message;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Slf4j
@Configuration
public class EmailStreamConsumer {

    private static final String MDC_EVENT_ID = "eventId";
    private static final String MDC_SOURCE_SERVICE = "sourceService";
    private static final String MDC_PROVIDER = "provider";
    private static final String MDC_ATTEMPT = "attempt";

    private final IEmailService service;
    private final EmailLogService emailLogService;
    private final EmailSuppressionService suppressionService;
    private final Validator validator;
    private final int totalAttempts;
    private final String mailProvider;

    public EmailStreamConsumer(
            IEmailService service,
            EmailLogService emailLogService,
            EmailSuppressionService suppressionService,
            Validator validator,
            @Value("${spring.cloud.stream.bindings.processEmail-in-0.consumer.max-attempts:3}") int maxRetries,
            @Value("${mail.provider:unknown}") String mailProvider) {
        this.service = service;
        this.emailLogService = emailLogService;
        this.suppressionService = suppressionService;
        this.validator = validator;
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

            String sourceService = event != null && event.sourceService() != null && !event.sourceService().isBlank()
                    ? event.sourceService()
                    : "unknown";
            MDC.put(MDC_EVENT_ID, event != null && event.eventId() != null ? event.eventId() : "null");
            MDC.put(MDC_SOURCE_SERVICE, sourceService);
            MDC.put(MDC_PROVIDER, mailProvider);
            MDC.put(MDC_ATTEMPT, String.valueOf(attempt));

            try {
                validatePayload(event, attempt);

                if (emailLogService.isAlreadySent(event.eventId())) {
                    log.info(
                            "Evento duplicado ignorado por idempotência | eventId={} | sourceService={}",
                            event.eventId(), event.sourceService()
                    );
                    return;
                }

                if (suppressionService.isSuppressed(event.to())) {
                    log.warn(
                            "Envio bloqueado: destinatário na suppression list | eventId={} | sourceService={} | to={}",
                            event.eventId(), event.sourceService(), event.to()
                    );
                    emailLogService.logSuppressed(event, mailProvider);
                    return;
                }

                boolean isFinalAttempt = attempt >= totalAttempts;
                service.send(event, attempt, isFinalAttempt);
            } finally {
                MDC.remove(MDC_EVENT_ID);
                MDC.remove(MDC_SOURCE_SERVICE);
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

        Set<ConstraintViolation<EmailEvent>> violations = validator.validate(event);
        if (!violations.isEmpty()) {
            String details = violations.stream()
                    .map(ConstraintViolation::getMessage)
                    .sorted()
                    .collect(Collectors.joining("; "));
            NonRetryableEmailException ex = new NonRetryableEmailException("Payload EmailEvent inválido: " + details);
            log.error(
                    "Payload inválido (sem retry) | eventId={} | sourceService={} | attempt={} | violations={}",
                    event.eventId(), event.sourceService(), attempt, details
            );
            emailLogService.logFailure(event, attempt, true, mailProvider, ex);
            throw ex;
        }
    }
}
