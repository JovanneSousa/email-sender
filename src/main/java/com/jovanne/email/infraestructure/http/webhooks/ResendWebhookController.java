package com.jovanne.email.infraestructure.http.webhooks;

import com.jovanne.email.application.dtos.ErrorResponseDTO;
import com.jovanne.email.application.dtos.ResendWebhookEvent;
import com.jovanne.email.application.services.EmailLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@RestController
@RequestMapping("/webhooks/resend")
@RequiredArgsConstructor
public class ResendWebhookController {

    private final EmailLogService emailLogService;
    private final SvixSignatureVerifier signatureVerifier;
    private final ObjectMapper objectMapper;

    @PostMapping
    public ResponseEntity<?> handleWebhook(
            @RequestHeader(value = "svix-id", required = false) String svixId,
            @RequestHeader(value = "svix-timestamp", required = false) String svixTimestamp,
            @RequestHeader(value = "svix-signature", required = false) String svixSignature,
            @RequestBody String rawPayload) {

        if (!signatureVerifier.verify(svixId, svixTimestamp, svixSignature, rawPayload)) {
            log.warn("Assinatura Svix inválida no webhook Resend | svixId={}", svixId);
            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .body(ErrorResponseDTO.of("Assinatura de webhook inválida.", MDC.get("traceId")));
        }

        ResendWebhookEvent event;
        try {
            event = objectMapper.readValue(rawPayload, ResendWebhookEvent.class);
        } catch (Exception ex) {
            log.warn("Payload JSON inválido no webhook Resend | svixId={}", svixId, ex);
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(ErrorResponseDTO.of("Payload de webhook inválido.", MDC.get("traceId")));
        }

        boolean processed = emailLogService.updateStatusFromWebhook(event, svixId, rawPayload);
        if (!processed) {
            // Retorna 200 OK mesmo quando email_id não é encontrado para evitar retry loop infinito do Resend
            log.warn("Webhook Resend aceito sem correspondência local | svixId={} | type={}", svixId, event.type());
        }

        return ResponseEntity.ok().build();
    }
}
