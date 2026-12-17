package com.jovanne.email.infraestructure.consumer.config;

import com.jovanne.email.application.services.EmailLogService;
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

    private static final String MDC_SOURCE_SERVICE = "sourceService";

    private final IEmailService service;
    private final EmailLogService emailLogService;
    private final Validator validator;
    private final int totalAttempts;

    public EmailStreamConsumer(
            IEmailService service,
            EmailLogService emailLogService,
            Validator validator,
            @Value("${spring.cloud.stream.bindings.processEmail-in-0.consumer.max-attempts:3}") int maxRetries) {
        this.service = service;
        this.emailLogService = emailLogService;
        this.validator = validator;
        this.totalAttempts = Math.max(1, maxRetries + 1);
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
            MDC.put(MDC_SOURCE_SERVICE, sourceService);

            try {
                validatePayload(event, attempt);

                boolean isFinalAttempt = attempt >= totalAttempts;
                service.send(event, attempt, isFinalAttempt);
            } finally {
                MDC.remove(MDC_SOURCE_SERVICE);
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
            emailLogService.logFailure(event, attempt, true, ex);
            throw ex;
        }
    }
}
