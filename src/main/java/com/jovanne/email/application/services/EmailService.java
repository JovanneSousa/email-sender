package com.jovanne.email.application.services;

import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.exceptions.EmailSendException;
import com.jovanne.email.domain.interfaces.IEmailService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(
        name = "mail.provider",
        havingValue = "smtp"
)
public class EmailService implements IEmailService {
    private final JavaMailSender mailSender;
    private final EmailLogService emailLogService;
    private final EmailTemplateService emailTemplateService;

    @Override
    public void send(EmailEvent event, int attempt, boolean isFinalAttempt) {
        try {
            MimeMessage message = createMessage(event);
            mailSender.send(message);
            log.info(
                    "Email enviado com sucesso | eventId={} | to={} | attempt={}",
                    event.eventId(), event.to(), attempt
            );
            emailLogService.logSuccess(event, attempt);
        } catch (Exception ex) {
            log.error(
                    "Falha ao enviar o email via SMTP | eventId={} | to={} | attempt={} | finalAttempt={}",
                    event.eventId(), event.to(), attempt, isFinalAttempt, ex
            );
            emailLogService.logFailure(event, attempt, isFinalAttempt, ex);
            throw new EmailSendException("Falha ao enviar email via SMTP para " + event.to(), ex);
        }
    }

    private MimeMessage createMessage(EmailEvent event) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper =
                new MimeMessageHelper(message, true, "UTF-8");

        helper.setTo(event.to());
        helper.setSubject(event.subject());
        helper.setText(
                emailTemplateService.renderEmail(event),
                true
        );

        return message;
    }
}
