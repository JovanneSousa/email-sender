package com.jovanne.email.application.services;

import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.entities.EmailSendLog;
import com.jovanne.email.domain.enums.EmailStatus;
import com.jovanne.email.domain.interfaces.IEmailLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class EmailLogServiceTest {

    @Mock
    private IEmailLogRepository repository;

    @InjectMocks
    private EmailLogService emailLogService;

    @Test
    void shouldPersistRetryingStatusOnIntermediateFailure() {
        EmailEvent event = validEvent("evt-1");

        emailLogService.logFailure(event, 2, false, new RuntimeException("SMTP timeout"));

        ArgumentCaptor<EmailSendLog> captor = ArgumentCaptor.forClass(EmailSendLog.class);
        verify(repository).save(captor.capture());

        EmailSendLog saved = captor.getValue();
        assertThat(saved.getEventId()).isEqualTo("evt-1");
        assertThat(saved.getToEmail()).isEqualTo("user@example.com");
        assertThat(saved.getStatus()).isEqualTo(EmailStatus.RETRYING);
        assertThat(saved.getAttempt()).isEqualTo(2);
        assertThat(saved.getErrorMessage()).isEqualTo("SMTP timeout");
    }

    @Test
    void shouldPersistFailedStatusOnFinalFailure() {
        EmailEvent event = validEvent("evt-2");

        emailLogService.logFailure(event, 4, true, new RuntimeException("Falha definitiva"));

        ArgumentCaptor<EmailSendLog> captor = ArgumentCaptor.forClass(EmailSendLog.class);
        verify(repository).save(captor.capture());

        EmailSendLog saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(saved.getAttempt()).isEqualTo(4);
        assertThat(saved.getErrorMessage()).isEqualTo("Falha definitiva");
    }

    private static EmailEvent validEvent(String eventId) {
        return new EmailEvent(
                eventId, "1.0", "auth-api", "user@example.com",
                "Assunto", "<p>Corpo</p>", "Corpo", "AuthSystem", null, false, Map.of()
        );
    }
}
