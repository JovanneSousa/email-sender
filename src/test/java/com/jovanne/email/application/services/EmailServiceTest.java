package com.jovanne.email.application.services;

import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.exceptions.EmailSendException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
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

    private EmailService emailService;

    @BeforeEach
    void setUp() {
        emailService = new EmailService(mailSender, emailLogService, "noreply@seudominio.com");
    }

    @Test
    void shouldSendEmailWithCustomFromNameReplyToAndTextBody() throws Exception {
        EmailEvent event = new EmailEvent(
                "evt-ok", "1.0", "fin-api", "user@example.com",
                "Assunto", "<h1>Olá</h1>", "Olá", "FinControl", "suporte@seudominio.com", false, Map.of()
        );
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));

        emailService.send(event, 1, false);

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        verify(emailLogService).logSuccess(event, 1, "smtp", null);
        verify(emailLogService, never()).logFailure(any(), anyInt(), anyBoolean(), anyString(), any());

        MimeMessage sent = captor.getValue();
        InternetAddress from = (InternetAddress) sent.getFrom()[0];
        assertThat(from.getAddress()).isEqualTo("noreply@seudominio.com");
        assertThat(from.getPersonal()).isEqualTo("FinControl");
        assertThat(((InternetAddress) sent.getReplyTo()[0]).getAddress()).isEqualTo("suporte@seudominio.com");
    }

    @Test
    void shouldUseDefaultFromNameWhenNotProvided() throws Exception {
        EmailEvent event = new EmailEvent(
                "evt-default", "1.0", "smart-api", "user@example.com",
                "Assunto", "<p>HTML</p>", null, null, null, false, Map.of()
        );
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));

        emailService.send(event, 1, false);

        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        InternetAddress from = (InternetAddress) captor.getValue().getFrom()[0];
        assertThat(from.getPersonal()).isEqualTo("Email Service");
    }

    @Test
    void shouldLogFailureAndRethrowEmailSendExceptionWhenProviderFails() {
        EmailEvent event = new EmailEvent(
                "evt-err", "1.0", "auth-api", "user@example.com",
                "Assunto", "<p>Corpo</p>", null, null, null, true, Map.of()
        );
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        MailSendException smtpError = new MailSendException("Connection refused");
        doThrow(smtpError).when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> emailService.send(event, 2, false))
                .isInstanceOf(EmailSendException.class)
                .hasCause(smtpError);

        verify(emailLogService).logFailure(eq(event), eq(2), eq(false), eq("smtp"), eq(smtpError));
    }
}
