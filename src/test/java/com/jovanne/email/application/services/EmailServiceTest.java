package com.jovanne.email.application.services;

import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.enums.EmailType;
import com.jovanne.email.domain.exceptions.EmailSendException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private EmailLogService emailLogService;

    @Mock
    private EmailTemplateService emailTemplateService;

    @InjectMocks
    private EmailService emailService;

    @Test
    void shouldSendEmailAndLogSuccess() {
        EmailEvent event = new EmailEvent("evt-ok", EmailType.RESET, "user@example.com", "Assunto", "Corpo", Map.of());
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        when(emailTemplateService.renderEmail(event)).thenReturn("<p>Corpo</p>");

        emailService.send(event, 1, false);

        verify(mailSender).send(any(MimeMessage.class));
        verify(emailLogService).logSuccess(event, 1);
        verify(emailLogService, never()).logFailure(any(), anyInt(), anyBoolean(), any());
    }

    @Test
    void shouldLogFailureAndRethrowEmailSendExceptionWhenProviderFails() {
        EmailEvent event = new EmailEvent("evt-err", EmailType.RESET, "user@example.com", "Assunto", "Corpo", Map.of());
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        when(emailTemplateService.renderEmail(event)).thenReturn("<p>Corpo</p>");
        MailSendException smtpError = new MailSendException("Connection refused");
        doThrow(smtpError).when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> emailService.send(event, 2, false))
                .isInstanceOf(EmailSendException.class)
                .hasCause(smtpError);

        verify(emailLogService).logFailure(eq(event), eq(2), eq(false), eq(smtpError));
    }
}
