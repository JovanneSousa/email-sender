package com.jovanne.email.infraestructure.observability;

import org.junit.jupiter.api.Test;
import org.springframework.boot.logging.LoggingInitializationContext;
import org.springframework.boot.logging.logback.LogbackLoggingSystem;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;

class LogbackLokiConfigTest {

    @Test
    void shouldLoadLogbackWithoutLokiInDev() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("dev");

        assertLogbackLoadsCleanly(env);
    }

    @Test
    void shouldLoadLogbackWithLokiWithoutAuth() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("hml", "loki-enabled");
        env.getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "loki.push-url", "http://localhost:3100/loki/api/v1/push",
                "loki.env", "hml"
        )));

        assertLogbackLoadsCleanly(env);
    }

    @Test
    void shouldLoadLogbackWithLokiAndBasicAuth() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prd", "loki-enabled", "loki-auth");
        env.getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "loki.push-url", "https://logs-prod.grafana.net/loki/api/v1/push",
                "loki.username", "123456",
                "loki.password", "glc_secret",
                "loki.env", "prd"
        )));

        assertLogbackLoadsCleanly(env);
    }

    private static void assertLogbackLoadsCleanly(MockEnvironment env) {
        LogbackLoggingSystem loggingSystem = new LogbackLoggingSystem(LogbackLokiConfigTest.class.getClassLoader());
        assertThatCode(() -> {
            loggingSystem.beforeInitialize();
            loggingSystem.initialize(new LoggingInitializationContext(env), "classpath:logback-spring.xml", null);
            loggingSystem.cleanUp();
        }).doesNotThrowAnyException();
    }
}
