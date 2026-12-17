package com.jovanne.email.infraestructure.http.webhooks;

import com.jovanne.email.application.dtos.ResendWebhookEvent;
import com.jovanne.email.application.services.EmailLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResendWebhookControllerTest {

    @Mock
    private EmailLogService emailLogService;

    @Mock
    private SvixSignatureVerifier signatureVerifier;

    private ResendWebhookController controller;

    @BeforeEach
    void setUp() {
        controller = new ResendWebhookController(emailLogService, signatureVerifier, new ObjectMapper());
    }

    @Test
    void shouldReturnUnauthorizedWhenSignatureIsInvalid() {
        when(signatureVerifier.verify("msg_1", "1700000000", "v1,bad", "{}")).thenReturn(false);

        ResponseEntity<?> response = controller.handleWebhook("msg_1", "1700000000", "v1,bad", "{}");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verifyNoInteractions(emailLogService);
    }

    @Test
    void shouldReturnOkWhenWebhookIsValidAndProcessed() {
        String payload = "{\"type\":\"email.delivered\",\"data\":{\"email_id\":\"re_123\"}}";
        when(signatureVerifier.verify("msg_2", "1700000000", "v1,ok", payload)).thenReturn(true);
        when(emailLogService.updateStatusFromWebhook(any(ResendWebhookEvent.class), eq("msg_2"), eq(payload)))
                .thenReturn(true);

        ResponseEntity<?> response = controller.handleWebhook("msg_2", "1700000000", "v1,ok", payload);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(emailLogService).updateStatusFromWebhook(any(ResendWebhookEvent.class), eq("msg_2"), eq(payload));
    }

    @Test
    void shouldReturnOkEvenWhenEmailIdIsUnknownToAvoidRetryLoop() {
        String payload = "{\"type\":\"email.delivered\",\"data\":{\"email_id\":\"re_unknown\"}}";
        when(signatureVerifier.verify("msg_3", "1700000000", "v1,ok", payload)).thenReturn(true);
        when(emailLogService.updateStatusFromWebhook(any(ResendWebhookEvent.class), eq("msg_3"), eq(payload)))
                .thenReturn(false);

        ResponseEntity<?> response = controller.handleWebhook("msg_3", "1700000000", "v1,ok", payload);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
