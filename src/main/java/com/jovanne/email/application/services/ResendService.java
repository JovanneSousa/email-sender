package com.jovanne.email.application.services;

import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.exceptions.EmailSendException;
import com.jovanne.email.domain.interfaces.IEmailService;
import com.resend.Resend;
import com.resend.core.exception.ResendException;
import com.resend.services.emails.model.CreateEmailOptions;
import com.resend.services.emails.model.CreateEmailResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@ConditionalOnProperty(
        name = "mail.provider",
        havingValue = "resend"
)
public class ResendService implements IEmailService {
    private final String fromDomain;
    private final Resend resend;
    private final EmailLogService emailLogService;
    private final EmailTemplateService emailTemplateService;

    public ResendService(
            @Value("${resend.api.key}") String apiKey,
             @Value("${resend.api.domain}") String fromDomain,
            EmailLogService emailLogService,
            EmailTemplateService emailTemplateService) {
        this.resend = new Resend(apiKey);
        this.fromDomain = "Email service " + "<" + fromDomain + ">";
        this.emailLogService = emailLogService;
        this.emailTemplateService = emailTemplateService;
    }

    @Override
    public void send(EmailEvent event, int attempt, boolean isFinalAttempt) {

        CreateEmailOptions params = CreateEmailOptions.builder()
                .from(fromDomain)
                .to(event.to())
                .subject(event.subject())
                .html(emailTemplateService.renderEmail(event))
                .build();

        try {
            CreateEmailResponse data = resend.emails().send(params);
            emailLogService.logSuccess(event, attempt, data.getId());
            log.info(
                    "Email enviado com sucesso | eventId={} | to={} | attempt={} | resendId={}",
                    event.eventId(), event.to(), attempt, data.getId()
            );
        } catch (ResendException e) {
            emailLogService.logFailure(event, attempt, isFinalAttempt, e);
            log.error(
                    "Falha ao enviar email via Resend | eventId={} | to={} | attempt={} | finalAttempt={}",
                    event.eventId(), event.to(), attempt, isFinalAttempt, e
            );
            throw new EmailSendException("Falha ao enviar email via Resend para " + event.to(), e);
        }
    }
}
