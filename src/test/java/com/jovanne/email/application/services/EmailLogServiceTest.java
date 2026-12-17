package com.jovanne.email.application.services;

import com.jovanne.email.application.dtos.Dados;
import com.jovanne.email.application.dtos.ResendWebhookEvent;
import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.entities.EmailMessage;
import com.jovanne.email.domain.entities.EmailMessageEvent;
import com.jovanne.email.domain.enums.EmailStatus;
import com.jovanne.email.domain.enums.SuppressionReason;
import com.jovanne.email.domain.interfaces.IEmailMessageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailLogServiceTest {

    @Mock
    private IEmailMessageRepository repository;

    @Mock
    private EmailSuppressionService suppressionService;

    @InjectMocks
    private EmailLogService emailLogService;

    @Test
    void shouldDetectAlreadySentEventForIdempotency() {
        EmailMessage existing = EmailMessage.fromEvent(validEvent("evt-dup", false), "resend", EmailStatus.SENT, 1, Instant.now());
        when(repository.findByEventId("evt-dup")).thenReturn(Optional.of(existing));

        assertThat(emailLogService.isAlreadySent("evt-dup")).isTrue();
    }

    @Test
    void shouldNotPersistBodyWhenEmailIsSensitive() {
        EmailEvent sensitiveEvent = validEvent("evt-sec", true);
        when(repository.findByEventId("evt-sec")).thenReturn(Optional.empty());
        when(repository.saveMessage(any(EmailMessage.class))).thenAnswer(inv -> inv.getArgument(0));

        emailLogService.logSuccess(sensitiveEvent, 1, "resend", "re_sec");

        ArgumentCaptor<EmailMessage> msgCaptor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(repository).saveMessage(msgCaptor.capture());
        verify(repository).saveEvent(any(EmailMessageEvent.class));

        EmailMessage saved = msgCaptor.getValue();
        assertThat(saved.isSensitive()).isTrue();
        assertThat(saved.getHtmlBody()).isNull();
        assertThat(saved.getTextBody()).isNull();
        assertThat(saved.getCurrentStatus()).isEqualTo(EmailStatus.SENT);
        assertThat(saved.getProviderMessageId()).isEqualTo("re_sec");
    }

    @Test
    void shouldPersistBodyWhenEmailIsNotSensitive() {
        EmailEvent normalEvent = validEvent("evt-norm", false);
        when(repository.findByEventId("evt-norm")).thenReturn(Optional.empty());
        when(repository.saveMessage(any(EmailMessage.class))).thenAnswer(inv -> inv.getArgument(0));

        emailLogService.logSuccess(normalEvent, 1, "smtp", null);

        ArgumentCaptor<EmailMessage> msgCaptor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(repository).saveMessage(msgCaptor.capture());

        EmailMessage saved = msgCaptor.getValue();
        assertThat(saved.getHtmlBody()).isEqualTo("<p>Corpo</p>");
        assertThat(saved.getTextBody()).isEqualTo("Corpo");
        assertThat(saved.getProvider()).isEqualTo("smtp");
    }

    @Test
    void shouldPersistRetryingOnIntermediateFailureAndFailedOnFinalFailure() {
        EmailEvent event = validEvent("evt-retry", false);
        when(repository.findByEventId("evt-retry")).thenReturn(Optional.empty());
        when(repository.saveMessage(any(EmailMessage.class))).thenAnswer(inv -> inv.getArgument(0));

        emailLogService.logFailure(event, 2, false, "smtp", new RuntimeException("SMTP timeout"));
        emailLogService.logFailure(event, 4, true, "smtp", new RuntimeException("Falha final"));

        ArgumentCaptor<EmailMessageEvent> eventCaptor = ArgumentCaptor.forClass(EmailMessageEvent.class);
        verify(repository, times(2)).saveEvent(eventCaptor.capture());

        assertThat(eventCaptor.getAllValues().get(0).getEventType()).isEqualTo("RETRYING");
        assertThat(eventCaptor.getAllValues().get(1).getEventType()).isEqualTo("FAILED");
    }

    @Test
    void shouldIgnoreDuplicateWebhookBySvixId() {
        ResendWebhookEvent webhook = new ResendWebhookEvent("email.delivered", new Dados("re_123", null, null));
        when(repository.existsEventByProviderEventId("svix_dup")).thenReturn(true);

        boolean result = emailLogService.updateStatusFromWebhook(webhook, "svix_dup", "{}");

        assertThat(result).isTrue();
        verify(repository, never()).saveMessage(any());
        verify(repository, never()).saveEvent(any());
    }

    @Test
    void shouldUpdateStatusAndAppendTimelineEventOnValidWebhook() {
        EmailMessage existing = EmailMessage.fromEvent(validEvent("evt-wh", false), "resend", EmailStatus.SENT, 1, Instant.now());
        existing.setProviderMessageId("re_wh");
        ResendWebhookEvent webhook = new ResendWebhookEvent("email.bounced", new Dados("re_wh", "hard", "Mailbox not found"));

        when(repository.existsEventByProviderEventId("svix_1")).thenReturn(false);
        when(repository.findByProviderMessageId("re_wh")).thenReturn(Optional.of(existing));
        when(suppressionService.shouldSuppressBounce("hard")).thenReturn(true);

        boolean result = emailLogService.updateStatusFromWebhook(webhook, "svix_1", "{\"type\":\"email.bounced\"}");

        assertThat(result).isTrue();
        assertThat(existing.getCurrentStatus()).isEqualTo(EmailStatus.BOUNCED);
        assertThat(existing.getLastError()).isEqualTo("Mailbox not found");
        verify(repository).saveMessage(existing);
        verify(repository).saveEvent(any(EmailMessageEvent.class));
        verify(suppressionService).suppressIfAbsent("user@example.com", SuppressionReason.HARD_BOUNCE, "Mailbox not found", "svix_1");
    }

    private static EmailEvent validEvent(String eventId, boolean sensitive) {
        return new EmailEvent(
                eventId, "1.0", "auth-api", "user@example.com",
                "Assunto", "<p>Corpo</p>", "Corpo", "AuthSystem", null, sensitive, Map.of()
        );
    }
}
