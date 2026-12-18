package com.jovanne.email.application.services;

import com.jovanne.email.application.dtos.EmailSuppressionDTO;
import com.jovanne.email.application.dtos.PagedResponseDTO;
import com.jovanne.email.domain.entities.EmailSuppression;
import com.jovanne.email.domain.enums.SuppressionReason;
import com.jovanne.email.domain.exceptions.ResourceNotFoundException;
import com.jovanne.email.domain.interfaces.IEmailSuppressionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailSuppressionService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 200;

    private final IEmailSuppressionRepository repository;

    public boolean isSuppressed(String email) {
        String normalized = EmailSuppression.normalizeEmail(email);
        if (normalized.isEmpty()) {
            return false;
        }
        return repository.existsByEmail(normalized);
    }

    public boolean shouldSuppressBounce(String bounceType) {
        if (bounceType == null || bounceType.isBlank()) {
            return true;
        }
        String normalized = bounceType.trim().toLowerCase(Locale.ROOT);
        return !normalized.contains("soft") && !normalized.contains("transient");
    }

    @Transactional
    public void suppressIfAbsent(String email, SuppressionReason reason, String details, String sourceEventId) {
        String normalized = EmailSuppression.normalizeEmail(email);
        if (normalized.isEmpty()) {
            return;
        }
        if (repository.existsByEmail(normalized)) {
            log.info("E-mail já presente na suppression list | email={} | reason={}", normalized, reason);
            return;
        }

        EmailSuppression suppression = new EmailSuppression(normalized, reason, details, sourceEventId, Instant.now());
        repository.save(suppression);
        log.warn("E-mail adicionado à suppression list | email={} | reason={} | sourceEventId={}", normalized, reason, sourceEventId);
    }

    public PagedResponseDTO<EmailSuppressionDTO> listSuppressions(String emailFilter, Integer page, Integer pageSize) {
        int safePage = page == null || page < 1 ? DEFAULT_PAGE : page;
        int safePageSize = pageSize == null || pageSize < 1 ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);

        PageRequest pageable = PageRequest.of(safePage - 1, safePageSize, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<EmailSuppression> result = repository.findAll(emailFilter, pageable);

        List<EmailSuppressionDTO> items = result.getContent().stream()
                .map(EmailSuppressionDTO::from)
                .toList();

        return new PagedResponseDTO<>(items, safePage, safePageSize, result.getTotalElements(), result.getTotalPages());
    }

    @Transactional
    public void removeSuppression(UUID id) {
        EmailSuppression existing = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Registro de suppression list não encontrado para o id=" + id));
        repository.deleteById(existing.getId());
        log.info("E-mail removido da suppression list | id={} | email={}", id, existing.getEmail());
    }
}
