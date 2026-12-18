package com.jovanne.email.infraestructure.http.controllers;

import com.jovanne.email.application.dtos.EmailSuppressionDTO;
import com.jovanne.email.application.dtos.PagedResponseDTO;
import com.jovanne.email.application.dtos.SuccessResponseDTO;
import com.jovanne.email.application.services.EmailSuppressionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/suppressions")
@RequiredArgsConstructor
@Tag(name = "Suppression List", description = "Gestão de bloqueios automáticos por hard bounce e spam complaint")
@SecurityRequirement(name = "bearerAuth")
public class EmailSuppressionController {

    private final EmailSuppressionService suppressionService;

    @GetMapping
    @PreAuthorize("hasAuthority('EMAIL:SUPPRESSION_GERENCIAR')")
    @Operation(summary = "Lista e-mails na suppression list com paginação e filtro")
    public ResponseEntity<SuccessResponseDTO<PagedResponseDTO<EmailSuppressionDTO>>> listSuppressions(
            @RequestParam(required = false) String email,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize) {
        return ResponseEntity.ok(SuccessResponseDTO.of(suppressionService.listSuppressions(email, page, pageSize)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('EMAIL:SUPPRESSION_GERENCIAR')")
    @Operation(summary = "Remove um e-mail da suppression list")
    public ResponseEntity<SuccessResponseDTO<Boolean>> removeSuppression(@PathVariable UUID id) {
        suppressionService.removeSuppression(id);
        return ResponseEntity.ok(SuccessResponseDTO.of(true));
    }
}
