package com.jovanne.email.application.services;

import com.jovanne.email.application.dtos.ResendWebhookEvent;
import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.entities.EmailMessage;
import com.jovanne.email.domain.entities.EmailMessageEvent;
import com.jovanne.email.domain.enums.EmailStatus;
import com.jovanne.email.domain.enums.SuppressionReason;
import com.jovanne.email.domain.interfaces.IEmailMessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailLogService {

    private final IEmailMessageRepository repository;
    private final EmailSuppressionService suppressionService;

    public boolean isAlreadySent(String eventId) {
        if (eventId == null || eventId.isBlank()) {
            return false;
        }
        return repository.findByEventId(eventId)
                .map(msg -> msg.getCurrentStatus().isDeliveredOrSent())
                .orElse(false);
    }

    @Transactional
    public void logSuccess(EmailEvent event, int attempt, String provider, String providerMessageId) {
        Instant now = Instant.now();
        EmailMessage message = upsertMessage(event, provider, EmailStatus.SENT, attempt, null, providerMessageId, now);
        repository.saveEvent(new EmailMessageEvent(
                message,
                EmailStatus.SENT.name(),
                attempt,
                null,
                null,
                null,
                now
        ));
    }

    @Transactional
    public void logFailure(EmailEvent event, int attempt, boolean isFinalAttempt, String provider, Exception ex) {
        Instant now = Instant.now();
        EmailStatus status = isFinalAttempt ? EmailStatus.FAILED : EmailStatus.RETRYING;
        String errorMessage = ex != null ? ex.getMessage() : "Erro desconhecido";
        EmailMessage message = upsertMessage(event, provider, status, attempt, errorMessage, null, now);
        repository.saveEvent(new EmailMessageEvent(
                message,
                status.name(),
                attempt,
                errorMessage,
                null,
                null,
                now
        ));
    }

    @Transactional
    public void logSuppressed(EmailEvent event, String provider) {
        Instant now = Instant.now();
        String reason = "Destinatário presente na suppression list";
        EmailMessage message = upsertMessage(event, provider, EmailStatus.SUPPRESSED, 0, reason, null, now);
        repository.saveEvent(new EmailMessageEvent(
                message,
                EmailStatus.SUPPRESSED.name(),
                0,
                reason,
                null,
                null,
                now
        ));
    }

    @Transactional
    public boolean updateStatusFromWebhook(ResendWebhookEvent event, String svixId, String rawPayload) {
        if (event == null || event.data() == null || event.data().email_id() == null) {
            log.warn("Webhook Resend recebido sem email_id | svixId={}", svixId);
            return false;
        }

        if (svixId != null && !svixId.isBlank() && repository.existsEventByProviderEventId(svixId)) {
            log.info("Webhook Resend duplicado ignorado por idempotência | svixId={} | emailId={}", svixId, event.data().email_id());
            return true;
        }

        Optional<EmailMessage> optionalMessage = repository.findByProviderMessageId(event.data().email_id());
        if (optionalMessage.isEmpty()) {
            log.warn("EmailMessage não encontrado para providerMessageId={} | svixId={}", event.data().email_id(), svixId);
            return false;
        }

        EmailMessage message = optionalMessage.get();
        Instant now = Instant.now();
        EmailStatus newStatus = mapWebhookStatus(event.type());

        if (newStatus != null && shouldApplyTransition(message.getCurrentStatus(), newStatus)) {
            message.setCurrentStatus(newStatus);
            if (event.data().reason() != null) {
                message.setLastError(event.data().reason());
            }
            message.setUpdatedAt(now);
            repository.saveMessage(message);
        }

        String eventType = newStatus != null ? newStatus.name() : event.type();
        repository.saveEvent(new EmailMessageEvent(
                message,
                eventType,
                message.getAttemptCount(),
                event.data().reason(),
                svixId,
                rawPayload,
                now
        ));

        if (newStatus == EmailStatus.COMPLAINED) {
            suppressionService.suppressIfAbsent(message.getToEmail(), SuppressionReason.COMPLAINT, event.data().reason(), svixId);
        } else if (newStatus == EmailStatus.BOUNCED && suppressionService.shouldSuppressBounce(event.data().bounce_type())) {
            suppressionService.suppressIfAbsent(message.getToEmail(), SuppressionReason.HARD_BOUNCE, event.data().reason(), svixId);
        }
        return true;
    }

    private EmailMessage upsertMessage(
            EmailEvent event,
            String provider,
            EmailStatus status,
            int attempt,
            String errorMessage,
            String providerMessageId,
            Instant now) {

        EmailMessage message = repository.findByEventId(event.eventId())
                .map(existing -> {
                    existing.setCurrentStatus(status);
                    existing.setAttemptCount(attempt);
                    existing.setProvider(provider);
                    if (providerMessageId != null) {
                        existing.setProviderMessageId(providerMessageId);
                    }
                    existing.setLastError(errorMessage);
                    existing.setUpdatedAt(now);
                    return existing;
                })
                .orElseGet(() -> {
                    EmailMessage created = EmailMessage.fromEvent(event, provider, status, attempt, now);
                    created.setProviderMessageId(providerMessageId);
                    created.setLastError(errorMessage);
                    return created;
                });

        return repository.saveMessage(message);
    }

    private static EmailStatus mapWebhookStatus(String webhookType) {
        if (webhookType == null) {
            return null;
        }
        return switch (webhookType) {
            case "email.delivered" -> EmailStatus.DELIVERED;
            case "email.bounced" -> EmailStatus.BOUNCED;
            case "email.complained" -> EmailStatus.COMPLAINED;
            default -> null;
        };
    }

    private static boolean shouldApplyTransition(EmailStatus current, EmailStatus next) {
        if (current == EmailStatus.COMPLAINED) {
            return false;
        }
        if (current == EmailStatus.DELIVERED && next == EmailStatus.SENT) {
            return false;
        }
        return true;
    }
}
