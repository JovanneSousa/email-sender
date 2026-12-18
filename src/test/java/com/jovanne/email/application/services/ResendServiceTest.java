package com.jovanne.email.application.services;

import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.exceptions.EmailSendException;
import com.resend.Resend;
import com.resend.core.exception.ResendException;
import com.resend.services.emails.Emails;
import com.resend.services.emails.model.CreateEmailOptions;
import com.resend.services.emails.model.CreateEmailResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResendServiceTest {

    @Mock
    private Resend resend;

    @Mock
    private Emails emails;

    @Mock
    private EmailLogService emailLogService;

    private ResendService resendService;

    @BeforeEach
    void setUp() {
        resendService = new ResendService(resend, "noreply@seudominio.com", emailLogService);
    }

    @Test
    void shouldBuildOptionsWithCustomFromNameReplyToAndTextBodyAndLogSuccess() throws Exception {
        EmailEvent event = new EmailEvent(
                "evt-resend-1", "1.0", "fin-api", "user@example.com",
                "Extrato", "<h1>Extrato</h1>", "Extrato", "FinControl", "suporte@seudominio.com", false, Map.of()
        );
        CreateEmailResponse response = new CreateEmailResponse();
        response.setId("re_123");
        when(resend.emails()).thenReturn(emails);
        when(emails.send(any(CreateEmailOptions.class))).thenReturn(response);

        resendService.send(event, 1, false);

        ArgumentCaptor<CreateEmailOptions> captor = ArgumentCaptor.forClass(CreateEmailOptions.class);
        verify(emails).send(captor.capture());
        verify(emailLogService).logSuccess(event, 1, "resend", "re_123");

        CreateEmailOptions options = captor.getValue();
        assertThat(options.getFrom()).isEqualTo("FinControl <noreply@seudominio.com>");
        assertThat(options.getTo()).containsExactly("user@example.com");
        assertThat(options.getSubject()).isEqualTo("Extrato");
        assertThat(options.getHtml()).isEqualTo("<h1>Extrato</h1>");
        assertThat(options.getText()).isEqualTo("Extrato");
        assertThat(options.getReplyTo()).containsExactly("suporte@seudominio.com");
    }

    @Test
    void shouldUseDefaultFromNameWhenBlank() {
        EmailEvent event = new EmailEvent(
                "evt-resend-2", "1.0", "auth-api", "user@example.com",
                "Boas-vindas", "<p>Bem-vindo</p>", null, "   ", null, false, Map.of()
        );

        CreateEmailOptions options = resendService.buildOptions(event);

        assertThat(options.getFrom()).isEqualTo("Email Service <noreply@seudominio.com>");
        assertThat(options.getText()).isNull();
        assertThat(options.getReplyTo()).isNull();
    }

    @Test
    void shouldLogFailureAndRethrowEmailSendExceptionOnResendError() throws Exception {
        EmailEvent event = new EmailEvent(
                "evt-resend-err", "1.0", "auth-api", "user@example.com",
                "Reset", "<p>Link</p>", null, "AuthSystem", null, true, Map.of()
        );
        ResendException resendError = new ResendException("Rate limit exceeded");
        when(resend.emails()).thenReturn(emails);
        when(emails.send(any(CreateEmailOptions.class))).thenThrow(resendError);

        assertThatThrownBy(() -> resendService.send(event, 4, true))
                .isInstanceOf(EmailSendException.class)
                .hasCause(resendError);

        verify(emailLogService).logFailure(eq(event), eq(4), eq(true), eq("resend"), eq(resendError));
    }
}
