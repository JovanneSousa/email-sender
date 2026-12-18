package com.jovanne.email.infraestructure.http.controllers;

import com.jovanne.email.application.dtos.PagedResponseDTO;
import com.jovanne.email.application.services.EmailSuppressionService;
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

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = EmailSuppressionControllerSecurityTest.TestApp.class,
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
class EmailSuppressionControllerSecurityTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({TestChannelBinderConfiguration.class, SecurityConfig.class, GlobalExceptionHandler.class, EmailSuppressionController.class})
    static class TestApp {
    }

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private EmailSuppressionService suppressionService;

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
    void shouldReturn401WithoutJwtAnd403WithoutSuppressionPermission() throws Exception {
        mockMvc.perform(get("/api/suppressions"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/suppressions")
                        .with(jwt().authorities(() -> "EMAIL:LOG_LER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldAllowListAndDeleteWithSuppressionPermission() throws Exception {
        UUID id = UUID.randomUUID();
        when(suppressionService.listSuppressions(any(), any(), any()))
                .thenReturn(new PagedResponseDTO<>(List.of(), 1, 20, 0, 0));

        mockMvc.perform(get("/api/suppressions")
                        .with(jwt().authorities(() -> "EMAIL:SUPPRESSION_GERENCIAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(delete("/api/suppressions/{id}", id)
                        .with(jwt().authorities(() -> "EMAIL:SUPPRESSION_GERENCIAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(true));

        verify(suppressionService).removeSuppression(id);
    }
}
