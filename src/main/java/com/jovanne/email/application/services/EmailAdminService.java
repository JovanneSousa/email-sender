package com.jovanne.email.application.services;

import com.jovanne.email.application.dtos.EmailMessageDetailDTO;
import com.jovanne.email.application.dtos.EmailMessageSummaryDTO;
import com.jovanne.email.application.dtos.EmailMetricsDTO;
import com.jovanne.email.application.dtos.PagedResponseDTO;
import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.entities.EmailMessage;
import com.jovanne.email.domain.entities.EmailMessageEvent;
import com.jovanne.email.domain.enums.EmailStatus;
import com.jovanne.email.domain.exceptions.BusinessRuleException;
import com.jovanne.email.domain.exceptions.ResourceNotFoundException;
import com.jovanne.email.domain.interfaces.IEmailMessageRepository;
import com.jovanne.email.domain.interfaces.IEmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailAdminService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 200;

    private final IEmailMessageRepository repository;
    private final IEmailService emailService;
    private final EmailSuppressionService suppressionService;

    public PagedResponseDTO<EmailMessageSummaryDTO> listMessages(
            EmailStatus status,
            String toEmail,
            String sourceService,
            String eventId,
            Instant startDate,
            Instant endDate,
            Integer page,
            Integer pageSize) {

        validateDateRange(startDate, endDate);

        int safePage = page == null || page < 1 ? DEFAULT_PAGE : page;
        int safePageSize = pageSize == null || pageSize < 1 ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);

        PageRequest pageable = PageRequest.of(safePage - 1, safePageSize, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<EmailMessage> result = repository.findAll(status, toEmail, sourceService, eventId, startDate, endDate, pageable);

        List<EmailMessageSummaryDTO> items = result.getContent().stream()
                .map(EmailMessageSummaryDTO::from)
                .toList();

        return new PagedResponseDTO<>(
                items,
                safePage,
                safePageSize,
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    public EmailMessageDetailDTO getMessageDetail(UUID id) {
        EmailMessage message = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("E-mail não encontrado para o id=" + id));
        List<EmailMessageEvent> events = repository.findEventsByMessageId(message.getId());
        return EmailMessageDetailDTO.from(message, events);
    }

    public EmailMessageDetailDTO resendMessage(UUID id, String requestedBy) {
        EmailMessage message = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("E-mail não encontrado para o id=" + id));

        if (message.isSensitive() || message.getHtmlBody() == null || message.getHtmlBody().isBlank()) {
            throw new BusinessRuleException("Reenvio não permitido para e-mails sensíveis ou sem conteúdo armazenado.");
        }

        if (suppressionService.isSuppressed(message.getToEmail())) {
            throw new BusinessRuleException("Reenvio bloqueado: destinatário presente na suppression list.");
        }

        int nextAttempt = (message.getAttemptCount() != null ? message.getAttemptCount() : 0) + 1;
        String actor = (requestedBy != null && !requestedBy.isBlank()) ? requestedBy : "unknown";

        repository.saveEvent(new EmailMessageEvent(
                message,
                "RESENT_BY_ADMIN",
                nextAttempt,
                "Solicitado por: " + actor,
                null,
                null,
                Instant.now()
        ));

        EmailEvent rebuiltEvent = new EmailEvent(
                message.getEventId(),
                message.getSchemaVersion(),
                message.getSourceService(),
                message.getToEmail(),
                message.getSubject(),
                message.getHtmlBody(),
                message.getTextBody(),
                message.getFromName(),
                message.getReplyTo(),
                false,
                Map.of("resentBy", actor)
        );

        log.info("Iniciando reenvio manual | id={} | eventId={} | requestedBy={} | attempt={}",
                id, message.getEventId(), actor, nextAttempt);

        emailService.send(rebuiltEvent, nextAttempt, true);

        EmailMessage refreshed = repository.findById(id).orElse(message);
        List<EmailMessageEvent> events = repository.findEventsByMessageId(refreshed.getId());
        return EmailMessageDetailDTO.from(refreshed, events);
    }

    public EmailMetricsDTO getMetrics(Instant startDate, Instant endDate, String sourceService) {
        validateDateRange(startDate, endDate);

        List<EmailMessage> messages = repository.findAllForMetrics(startDate, endDate, sourceService);
        long total = messages.size();
        long sent = 0;
        long delivered = 0;
        long bounced = 0;
        long complained = 0;
        long failed = 0;
        long retrying = 0;
        long suppressed = 0;

        Map<String, Long> bySource = new LinkedHashMap<>();
        Map<String, Long> byProvider = new LinkedHashMap<>();

        for (EmailMessage msg : messages) {
            if (msg.getCurrentStatus() != null) {
                switch (msg.getCurrentStatus()) {
                    case SENT -> sent++;
                    case DELIVERED -> delivered++;
                    case BOUNCED -> bounced++;
                    case COMPLAINED -> complained++;
                    case FAILED -> failed++;
                    case RETRYING -> retrying++;
                    case SUPPRESSED -> suppressed++;
                    case QUEUED -> { }
                }
            }
            bySource.merge(msg.getSourceService() != null ? msg.getSourceService() : "unknown", 1L, Long::sum);
            byProvider.merge(msg.getProvider() != null ? msg.getProvider() : "unknown", 1L, Long::sum);
        }

        double deliveryRate = total == 0 ? 0.0 : round2((delivered * 100.0) / total);
        double bounceRate = total == 0 ? 0.0 : round2((bounced * 100.0) / total);

        return new EmailMetricsDTO(
                total, sent, delivered, bounced, complained, failed, retrying, suppressed,
                deliveryRate, bounceRate, bySource, byProvider
        );
    }

    private static void validateDateRange(Instant startDate, Instant endDate) {
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("startDate não pode ser maior que endDate.");
        }
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
