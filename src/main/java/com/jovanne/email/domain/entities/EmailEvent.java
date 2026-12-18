package com.jovanne.email.domain.entities;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record EmailEvent(
        @NotBlank(message = "eventId é obrigatório") String eventId,
        @NotBlank(message = "schemaVersion é obrigatório") String schemaVersion,
        @NotBlank(message = "sourceService é obrigatório") String sourceService,
        @NotBlank(message = "to é obrigatório") @Email(message = "to deve ser um e-mail válido") String to,
        @NotBlank(message = "subject é obrigatório") String subject,
        @NotBlank(message = "htmlBody é obrigatório") String htmlBody,
        String textBody,
        String fromName,
        @Email(message = "replyTo deve ser um e-mail válido") String replyTo,
        boolean sensitive,
        Map<String, Object> metadata
) {}
