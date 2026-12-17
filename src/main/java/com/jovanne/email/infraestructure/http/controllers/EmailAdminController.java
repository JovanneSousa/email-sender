package com.jovanne.email.infraestructure.http.controllers;

import com.jovanne.email.application.dtos.*;
import com.jovanne.email.application.services.EmailAdminService;
import com.jovanne.email.domain.enums.EmailStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/emails")
@RequiredArgsConstructor
@Tag(name = "Emails Admin", description = "Consulta de histórico, timeline, métricas e reenvio manual de e-mails")
@SecurityRequirement(name = "bearerAuth")
public class EmailAdminController {

    private final EmailAdminService emailAdminService;

    @GetMapping
    @PreAuthorize("hasAuthority('EMAIL:LOG_LER')")
    @Operation(summary = "Lista e-mails enviados com paginação e filtros")
    public ResponseEntity<SuccessResponseDTO<PagedResponseDTO<EmailMessageSummaryDTO>>> listMessages(
            @RequestParam(required = false) EmailStatus status,
            @RequestParam(required = false) String toEmail,
            @RequestParam(required = false) String sourceService,
            @RequestParam(required = false) String eventId,
            @RequestParam(required = false) Instant startDate,
            @RequestParam(required = false) Instant endDate,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize) {

        PagedResponseDTO<EmailMessageSummaryDTO> result = emailAdminService.listMessages(
                status, toEmail, sourceService, eventId, startDate, endDate, page, pageSize
        );
        return ResponseEntity.ok(SuccessResponseDTO.of(result));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('EMAIL:LOG_LER')")
    @Operation(summary = "Retorna detalhe de um e-mail e sua timeline de eventos")
    public ResponseEntity<SuccessResponseDTO<EmailMessageDetailDTO>> getMessageDetail(@PathVariable UUID id) {
        return ResponseEntity.ok(SuccessResponseDTO.of(emailAdminService.getMessageDetail(id)));
    }

    @PostMapping("/{id}/resend")
    @PreAuthorize("hasAuthority('EMAIL:REENVIAR')")
    @Operation(summary = "Reenvia manualmente um e-mail não sensível")
    public ResponseEntity<SuccessResponseDTO<EmailMessageDetailDTO>> resendMessage(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        String requestedBy = resolveActor(jwt);
        return ResponseEntity.ok(SuccessResponseDTO.of(emailAdminService.resendMessage(id, requestedBy)));
    }

    @GetMapping("/metrics")
    @PreAuthorize("hasAuthority('EMAIL:LOG_LER')")
    @Operation(summary = "Retorna indicadores agregados de entregabilidade por período e sistema")
    public ResponseEntity<SuccessResponseDTO<EmailMetricsDTO>> getMetrics(
            @RequestParam(required = false) Instant startDate,
            @RequestParam(required = false) Instant endDate,
            @RequestParam(required = false) String sourceService) {
        return ResponseEntity.ok(SuccessResponseDTO.of(emailAdminService.getMetrics(startDate, endDate, sourceService)));
    }

    private static String resolveActor(Jwt jwt) {
        if (jwt == null) {
            return "unknown";
        }
        String email = jwt.getClaimAsString("email");
        if (email != null && !email.isBlank()) {
            return email;
        }
        return jwt.getSubject() != null ? jwt.getSubject() : "unknown";
    }
}
