package com.jovanne.email.application.services;

import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.exceptions.EmailSendException;
import com.jovanne.email.domain.interfaces.IEmailService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.io.UnsupportedEncodingException;

@Slf4j
@Service
@ConditionalOnProperty(
        name = "mail.provider",
        havingValue = "smtp"
)
public class EmailService implements IEmailService {

    private static final String DEFAULT_FROM_NAME = "Email Service";

    private final JavaMailSender mailSender;
    private final EmailLogService emailLogService;
    private final String fromAddress;

    public EmailService(
            JavaMailSender mailSender,
            EmailLogService emailLogService,
            @Value("${mail.from:${spring.mail.username:}}") String fromAddress) {
        this.mailSender = mailSender;
        this.emailLogService = emailLogService;
        this.fromAddress = fromAddress;
    }

    @Override
    public void send(EmailEvent event, int attempt, boolean isFinalAttempt) {
        try {
            MimeMessage message = createMessage(event);
            mailSender.send(message);
            log.info(
                    "Email enviado com sucesso | eventId={} | sourceService={} | to={} | attempt={}",
                    event.eventId(), event.sourceService(), event.to(), attempt
            );
            emailLogService.logSuccess(event, attempt, "smtp", null);
        } catch (Exception ex) {
            log.error(
                    "Falha ao enviar o email via SMTP | eventId={} | sourceService={} | to={} | attempt={} | finalAttempt={}",
                    event.eventId(), event.sourceService(), event.to(), attempt, isFinalAttempt, ex
            );
            emailLogService.logFailure(event, attempt, isFinalAttempt, "smtp", ex);
            throw new EmailSendException("Falha ao enviar email via SMTP para " + event.to(), ex);
        }
    }

    private MimeMessage createMessage(EmailEvent event) throws MessagingException, UnsupportedEncodingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        if (hasText(fromAddress)) {
            String displayName = hasText(event.fromName()) ? event.fromName().trim() : DEFAULT_FROM_NAME;
            helper.setFrom(fromAddress.trim(), displayName);
        }
        if (hasText(event.replyTo())) {
            helper.setReplyTo(event.replyTo().trim());
        }

        helper.setTo(event.to());
        helper.setSubject(event.subject());

        if (hasText(event.textBody())) {
            helper.setText(event.textBody(), event.htmlBody());
        } else {
            helper.setText(event.htmlBody(), true);
        }

        return message;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
