package com.jovanne.email.application.services;

import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.enums.EmailType;
import com.jovanne.email.domain.exceptions.EmailSendException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Service
@RequiredArgsConstructor
public class EmailTemplateService {
    private final TemplateEngine templateEngine;

    public String renderEmail(EmailEvent event) {
        Context context = new Context();
        context.setVariable("subject", event.subject());
        context.setVariable("name", event.type());
        context.setVariable("message", event.body());

        return switch (event.type()) {
            case EmailType.RESET -> templateEngine.process("EmailTemplate.html", context);
            case EmailType.GENERIC -> templateEngine.process("GenericTemplate.html", context);
            case EmailType.WELCOME -> templateEngine.process("WelcomeTemplate.html", context);
        };
    }
}
