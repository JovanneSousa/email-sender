package com.jovanne.email.infraestructure.http.controllers;

import com.jovanne.email.application.dtos.EmailMessageDetailDTO;
import com.jovanne.email.application.dtos.EmailMetricsDTO;
import com.jovanne.email.application.dtos.PagedResponseDTO;
import com.jovanne.email.application.services.EmailAdminService;
import com.jovanne.email.domain.enums.EmailStatus;
import com.jovanne.email.infraestructure.http.handlers.GlobalExceptionHandler;
import com.jovanne.email.infraestructure.security.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.stream.binder.test.TestChannelBinderConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = EmailAdminControllerSecurityTest.TestApp.class,
        properties = {
                "spring.cloud.function.definition=none",
                "cors.allowed-origins=http://localhost:5173",
                "spring.autoconfigure.exclude=" +
                        "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration," +
                        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration," +
                        "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration," +
                        "org.springframework.boot.amqp.autoconfigure.RabbitAutoConfiguration," +
                        "org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration"
        }
)
class EmailAdminControllerSecurityTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({TestChannelBinderConfiguration.class, SecurityConfig.class, GlobalExceptionHandler.class, EmailAdminController.class, EmailController.class})
    static class TestApp {
    }

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private EmailAdminService emailAdminService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void shouldAllowPublicAccessToHealthEndpoint() throws Exception {
        mockMvc.perform(get("/email/health"))
                .andExpect(status().isOk());
    }

    @Test
    void shouldReturn401WhenMissingJwtOnAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/emails"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void shouldReturn403WhenJwtLacksRequiredPermission() throws Exception {
        mockMvc.perform(get("/api/emails")
                        .with(jwt().jwt(j -> j.claim("permission", List.of("FIN:TRN_LER")))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void shouldReturn200WithSuccessEnvelopeWhenAuthorizedToReadEmails() throws Exception {
        when(emailAdminService.listMessages(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PagedResponseDTO<>(List.of(), 1, 20, 0, 0));

        mockMvc.perform(get("/api/emails")
                        .with(jwt().jwt(j -> j.claim("permission", List.of("EMAIL:LOG_LER")))
                                .authorities(() -> "EMAIL:LOG_LER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.page").value(1));
    }

    @Test
    void shouldReturn200OnMetricsWhenAuthorized() throws Exception {
        when(emailAdminService.getMetrics(any(), any(), any()))
                .thenReturn(new EmailMetricsDTO(10, 2, 7, 1, 0, 0, 0, 0, 70.0, 10.0, Map.of("fin-api", 10L), Map.of("resend", 10L)));

        mockMvc.perform(get("/api/emails/metrics")
                        .with(jwt().authorities(() -> "EMAIL:LOG_LER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.deliveryRate").value(70.0));
    }

    @Test
    void shouldRequireResendPermissionForManualResend() throws Exception {
        UUID id = UUID.randomUUID();
        EmailMessageDetailDTO detail = new EmailMessageDetailDTO(
                id, "evt-1", "1.0", "fin-api", "user@example.com", "Assunto",
                "FinControl", null, "<p>Oi</p>", "Oi", false, "resend", "re_1",
                EmailStatus.SENT, 2, null, Instant.now(), Instant.now(), List.of()
        );
        when(emailAdminService.resendMessage(eq(id), eq("admin@empresa.com"))).thenReturn(detail);

        mockMvc.perform(post("/api/emails/{id}/resend", id)
                        .with(jwt().authorities(() -> "EMAIL:LOG_LER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/emails/{id}/resend", id)
                        .with(jwt().jwt(j -> j.claim("email", "admin@empresa.com"))
                                .authorities(() -> "EMAIL:REENVIAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(id.toString()));
    }
}
