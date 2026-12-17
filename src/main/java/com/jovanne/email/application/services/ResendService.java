package com.jovanne.email.application.services;

import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.exceptions.EmailSendException;
import com.jovanne.email.domain.interfaces.IEmailService;
import com.resend.Resend;
import com.resend.core.exception.ResendException;
import com.resend.services.emails.model.CreateEmailOptions;
import com.resend.services.emails.model.CreateEmailResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@ConditionalOnProperty(
        name = "mail.provider",
        havingValue = "resend"
)
public class ResendService implements IEmailService {

    private static final String DEFAULT_FROM_NAME = "Email Service";

    private final String fromDomain;
    private final Resend resend;
    private final EmailLogService emailLogService;

    @Autowired
    public ResendService(
            @Value("${resend.api.key}") String apiKey,
            @Value("${resend.api.domain}") String fromDomain,
            EmailLogService emailLogService) {
        this(new Resend(apiKey), fromDomain, emailLogService);
    }

    ResendService(Resend resend, String fromDomain, EmailLogService emailLogService) {
        this.resend = resend;
        this.fromDomain = fromDomain;
        this.emailLogService = emailLogService;
    }

    @Override
    public void send(EmailEvent event, int attempt, boolean isFinalAttempt) {
        CreateEmailOptions params = buildOptions(event);

        try {
            CreateEmailResponse data = resend.emails().send(params);
            emailLogService.logSuccess(event, attempt, "resend", data.getId());
            log.info(
                    "Email enviado com sucesso | eventId={} | sourceService={} | to={} | attempt={} | resendId={}",
                    event.eventId(), event.sourceService(), event.to(), attempt, data.getId()
            );
        } catch (ResendException e) {
            emailLogService.logFailure(event, attempt, isFinalAttempt, "resend", e);
            log.error(
                    "Falha ao enviar email via Resend | eventId={} | sourceService={} | to={} | attempt={} | finalAttempt={}",
                    event.eventId(), event.sourceService(), event.to(), attempt, isFinalAttempt, e
            );
            throw new EmailSendException("Falha ao enviar email via Resend para " + event.to(), e);
        }
    }

    CreateEmailOptions buildOptions(EmailEvent event) {
        String displayName = hasText(event.fromName()) ? event.fromName().trim() : DEFAULT_FROM_NAME;
        CreateEmailOptions.Builder builder = CreateEmailOptions.builder()
                .from(displayName + " <" + fromDomain + ">")
                .to(event.to())
                .subject(event.subject())
                .html(event.htmlBody());

        if (hasText(event.textBody())) {
            builder.text(event.textBody());
        }
        if (hasText(event.replyTo())) {
            builder.replyTo(event.replyTo().trim());
        }

        return builder.build();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
