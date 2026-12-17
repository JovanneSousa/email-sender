package com.jovanne.email.infraestructure.data;

import com.jovanne.email.domain.entities.EmailEvent;
import com.jovanne.email.domain.entities.EmailMessage;
import com.jovanne.email.domain.entities.EmailMessageEvent;
import com.jovanne.email.domain.entities.EmailSuppression;
import com.jovanne.email.domain.enums.EmailStatus;
import com.jovanne.email.domain.enums.SuppressionReason;
import com.jovanne.email.domain.interfaces.IEmailMessageRepository;
import com.jovanne.email.domain.interfaces.IEmailSuppressionRepository;
import com.jovanne.email.infraestructure.data.repositories.JpaEmailMessageRepository;
import com.jovanne.email.infraestructure.data.repositories.JpaEmailSuppressionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        classes = PostgresFlywayIntegrationTest.TestApp.class,
        properties = {
                "spring.flyway.enabled=true",
                "spring.flyway.baseline-on-migrate=true",
                "spring.jpa.hibernate.ddl-auto=validate",
                "spring.autoconfigure.exclude=" +
                        "org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration," +
                        "org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration," +
                        "org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration," +
                        "org.springframework.boot.security.oauth2.server.resource.autoconfigure.servlet.OAuth2ResourceServerAutoConfiguration"
        }
)
class PostgresFlywayIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan("com.jovanne.email.domain.entities")
    @EnableJpaRepositories("com.jovanne.email.infraestructure.data.repositories")
    @Import({JpaEmailMessageRepository.class, JpaEmailSuppressionRepository.class})
    static class TestApp {
    }

    @Autowired
    private IEmailMessageRepository messageRepository;

    @Autowired
    private IEmailSuppressionRepository suppressionRepository;

    @Test
    @Transactional
    void shouldValidateFlywayMigrationsPersistEntitiesAndPurgeExpiredBodies() {
        Instant oldTime = Instant.now().minus(45, ChronoUnit.DAYS);
        Instant recentTime = Instant.now().minus(5, ChronoUnit.DAYS);

        EmailEvent oldEvent = new EmailEvent("it-old", "1.0", "fin-api", "old@example.com", "Old", "<p>Old</p>", "Old", null, null, false, Map.of());
        EmailEvent recentEvent = new EmailEvent("it-new", "1.0", "fin-api", "new@example.com", "New", "<p>New</p>", "New", null, null, false, Map.of());

        EmailMessage oldMsg = messageRepository.saveMessage(EmailMessage.fromEvent(oldEvent, "resend", EmailStatus.DELIVERED, 1, oldTime));
        EmailMessage recentMsg = messageRepository.saveMessage(EmailMessage.fromEvent(recentEvent, "resend", EmailStatus.DELIVERED, 1, recentTime));
        messageRepository.saveEvent(new EmailMessageEvent(oldMsg, "DELIVERED", 1, null, "svix_it_1", null, oldTime));

        suppressionRepository.save(new EmailSuppression("blocked@example.com", SuppressionReason.HARD_BOUNCE, "550", "svix_it_2", Instant.now()));

        Instant now = Instant.now();
        int purged = messageRepository.purgeExpiredBodies(now.minus(30, ChronoUnit.DAYS), now);

        assertThat(purged).isEqualTo(1);
        assertThat(messageRepository.findById(oldMsg.getId()).orElseThrow().getHtmlBody()).isNull();
        assertThat(messageRepository.findById(recentMsg.getId()).orElseThrow().getHtmlBody()).isEqualTo("<p>New</p>");
        assertThat(suppressionRepository.existsByEmail("blocked@example.com")).isTrue();
    }
}
