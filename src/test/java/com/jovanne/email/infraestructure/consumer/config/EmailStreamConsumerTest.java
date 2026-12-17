package com.jovanne.email.infraestructure.consumer.config;

import com.jovanne.email.application.services.EmailLogService;
import com.jovanne.email.application.services.EmailSuppressionService;
import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.exceptions.EmailSendException;
import com.jovanne.email.domain.exceptions.NonRetryableEmailException;
import com.jovanne.email.domain.interfaces.IEmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.stream.binder.test.InputDestination;
import org.springframework.cloud.stream.binder.test.TestChannelBinderConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.integration.IntegrationMessageHeaderAccessor;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.SubscribableChannel;
import org.springframework.messaging.support.ErrorMessage;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(
        classes = EmailStreamConsumerTest.TestApp.class,
        properties = {
                "spring.cloud.function.definition=processEmail",
                "spring.cloud.stream.bindings.processEmail-in-0.destination=email.exchange",
                "spring.cloud.stream.bindings.processEmail-in-0.group=email-service.queue",
                "spring.cloud.stream.bindings.processEmail-in-0.consumer.max-attempts=3",
                "spring.cloud.stream.bindings.processEmail-in-0.consumer.back-off-initial-interval=10",
                "spring.cloud.stream.bindings.processEmail-in-0.consumer.back-off-multiplier=1.0",
                "spring.cloud.stream.bindings.processEmail-in-0.consumer.back-off-max-interval=10",
                "spring.cloud.stream.bindings.processEmail-in-0.consumer.default-retryable=true",
                "spring.cloud.stream.bindings.processEmail-in-0.consumer.retryable-exceptions.com.jovanne.email.domain.exceptions.NonRetryableEmailException=false",
                "EMAIL_EXCHANGE=email.exchange",
                "EMAIL_QUEUE=email-service.queue",
                "EMAIL_ROUTING_KEY=email.send.#",
                "EMAIL_DLX=email.dlx",
                "EMAIL_DLQ=email-service.dlq",
                "EMAIL_DLQ_ROUTING_KEY=email.dlq",
                "DB_URL=jdbc:postgresql://localhost:5432/test",
                "DB_USER=test",
                "DB_PASS=test",
                "MAIL_HOST=localhost",
                "MAIL_PORT=25",
                "MAIL_USERNAME=test",
                "MAIL_PASSWORD=test",
                "RABBIT_HOST=localhost",
                "RABBIT_PORT=5672",
                "RABBIT_USER=guest",
                "RABBIT_PASS=guest",
                "MAIL_PROVIDER=smtp",
                "DOMAIN_USER=test@example.com",
                "API_KEY=test-key",
                "spring.autoconfigure.exclude=" +
                        "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration," +
                        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration," +
                        "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration," +
                        "org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration," +
                        "org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration"
        }
)
class EmailStreamConsumerTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({TestChannelBinderConfiguration.class, EmailStreamConsumer.class})
    static class TestApp {
    }

    @Autowired
    private InputDestination inputDestination;

    @Autowired
    @Qualifier("errorChannel")
    private SubscribableChannel errorChannel;

    @MockitoBean
    private IEmailService emailService;

    @MockitoBean
    private EmailLogService emailLogService;

    @MockitoBean
    private EmailSuppressionService suppressionService;

    private final List<ErrorMessage> capturedErrors = new ArrayList<>();

    @BeforeEach
    void resetMocks() {
        reset(emailService, emailLogService, suppressionService);
        capturedErrors.clear();
    }

    @Test
    void shouldProcessValidMessageOnFirstAttemptAndPopulateSourceServiceMdc() {
        EmailEvent event = validEvent("evt-1");
        List<String> capturedSourceService = new ArrayList<>();
        doAnswer(invocation -> {
            capturedSourceService.add(MDC.get("sourceService"));
            return null;
        }).when(emailService).send(event, 1, false);

        inputDestination.send(MessageBuilder.withPayload(event).build(), "email.exchange");

        verify(emailService, times(1)).send(event, 1, false);
        assertThat(capturedSourceService).containsExactly("fin-api");
        assertThat(MDC.get("sourceService")).isNull();
    }

    @Test
    void shouldRetryTransientFailuresAndSucceedOnThirdAttempt() {
        EmailEvent event = validEvent("evt-2");
        doThrow(new EmailSendException("Erro temporário 1"))
                .doThrow(new EmailSendException("Erro temporário 2"))
                .doNothing()
                .when(emailService).send(eq(event), anyInt(), anyBoolean());

        inputDestination.send(MessageBuilder.withPayload(event).build(), "email.exchange");

        verify(emailService, times(3)).send(eq(event), anyInt(), anyBoolean());
    }

    @Test
    void shouldExhaustMaxAttemptsAndRouteToErrorChannel() {
        EmailEvent event = validEvent("evt-3");
        doThrow(new EmailSendException("Provedor fora do ar"))
                .when(emailService).send(eq(event), anyInt(), anyBoolean());

        sendCapturingErrors(event);

        verify(emailService, times(4)).send(eq(event), anyInt(), anyBoolean());
        assertThat(capturedErrors).hasSize(1);
        assertThat(capturedErrors.getFirst().getPayload()).hasRootCauseInstanceOf(EmailSendException.class);
    }

    @Test
    void shouldNotRetryWhenBeanValidationFailsOnInvalidEmailOrMissingHtmlBody() {
        EmailEvent invalidEvent = new EmailEvent(
                "evt-4", "1.0", "", "email-invalido",
                "Assunto", "   ", null, null, "reply-invalido", false, Map.of()
        );

        sendCapturingErrors(invalidEvent);

        verify(emailService, never()).send(any(), anyInt(), anyBoolean());
        verify(emailLogService, times(1)).logFailure(eq(invalidEvent), eq(1), eq(true), eq("smtp"), any(NonRetryableEmailException.class));
        assertThat(capturedErrors).hasSize(1);
        assertThat(capturedErrors.getFirst().getPayload()).hasRootCauseInstanceOf(NonRetryableEmailException.class);
        assertThat(MDC.get("sourceService")).isNull();
    }

    @Test
    void shouldMarkFinalAttemptWhenDeliveryAttemptHeaderReachesMaxAttempts() {
        EmailEvent event = validEvent("evt-5");

        inputDestination.send(
                MessageBuilder.withPayload(event)
                        .setHeader(IntegrationMessageHeaderAccessor.DELIVERY_ATTEMPT, new AtomicInteger(4))
                        .build(),
                "email.exchange"
        );

        verify(emailService, times(1)).send(event, 4, true);
    }

    private void sendCapturingErrors(EmailEvent event) {
        MessageHandler handler = message -> {
            if (message instanceof ErrorMessage errorMessage) {
                capturedErrors.add(errorMessage);
            }
        };
        errorChannel.subscribe(handler);
        try {
            inputDestination.send(MessageBuilder.withPayload(event).build(), "email.exchange");
        } finally {
            errorChannel.unsubscribe(handler);
        }
    }

    private static EmailEvent validEvent(String eventId) {
        return new EmailEvent(
                eventId, "1.0", "fin-api", "user@example.com",
                "Assunto", "<p>Corpo</p>", "Corpo", "FinControl", "suporte@example.com", false, Map.of()
        );
    }

    @Test
    void shouldPopulateAndCleanMdcDuringMessageProcessing() {
        EmailEvent event = validEvent("evt-mdc");
        List<String> capturedMdc = new ArrayList<>();

        doAnswer(invocation -> {
            capturedMdc.add(MDC.get("eventId"));
            capturedMdc.add(MDC.get("sourceService"));
            capturedMdc.add(MDC.get("provider"));
            capturedMdc.add(MDC.get("attempt"));
            return null;
        }).when(emailService).send(eq(event), eq(1), eq(false));

        inputDestination.send(MessageBuilder.withPayload(event).build(), "email.exchange");

        assertThat(capturedMdc).containsExactly("evt-mdc", "fin-api", "smtp", "1");
        assertThat(MDC.get("eventId")).isNull();
        assertThat(MDC.get("sourceService")).isNull();
        assertThat(MDC.get("provider")).isNull();
        assertThat(MDC.get("attempt")).isNull();
    }

    @Test
    void shouldSkipSendingWhenEventWasAlreadySent() {
        EmailEvent event = validEvent("evt-already-sent");
        when(emailLogService.isAlreadySent("evt-already-sent")).thenReturn(true);

        inputDestination.send(MessageBuilder.withPayload(event).build(), "email.exchange");

        verify(emailService, never()).send(any(), anyInt(), anyBoolean());
    }

    @Test
    void shouldSuppressAndSkipSendingWhenRecipientIsInSuppressionList() {
        EmailEvent event = validEvent("evt-suppressed");
        when(suppressionService.isSuppressed("user@example.com")).thenReturn(true);

        inputDestination.send(MessageBuilder.withPayload(event).build(), "email.exchange");

        verify(emailService, never()).send(any(), anyInt(), anyBoolean());
        verify(emailLogService).logSuppressed(event, "smtp");
    }
}
