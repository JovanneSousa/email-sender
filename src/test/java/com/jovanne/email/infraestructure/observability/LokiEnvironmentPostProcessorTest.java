package com.jovanne.email.infraestructure.observability;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LokiEnvironmentPostProcessorTest {

    private final LokiEnvironmentPostProcessor processor = new LokiEnvironmentPostProcessor();

    @Test
    void shouldAllowDevWithoutLokiUrlAndDisableLoki() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("dev");

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("loki.env")).isEqualTo("dev");
        assertThat(env.getProperty("loki.enabled", Boolean.class)).isFalse();
        assertThat(env.getActiveProfiles()).doesNotContain(LokiEnvironmentPostProcessor.LOKI_ENABLED_PROFILE);
    }

    @Test
    void shouldFailFastInProductionWhenLokiUrlIsMissing() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("production");

        assertThatThrownBy(() -> processor.postProcessEnvironment(env, new SpringApplication()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("LOKI_URL")
                .hasMessageContaining("prd");
    }

    @Test
    void shouldNormalizeEnvAndAppendPushPathAndActivateProfilesWhenConfigured() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("preview");
        env.getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "loki.url", "https://logs-prod.grafana.net/",
                "loki.username", "12345",
                "loki.password", "secret"
        )));

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("loki.env")).isEqualTo("hml");
        assertThat(env.getProperty("loki.push-url")).isEqualTo("https://logs-prod.grafana.net/loki/api/v1/push");
        assertThat(env.getProperty("loki.enabled", Boolean.class)).isTrue();
        assertThat(env.getActiveProfiles()).contains(
                LokiEnvironmentPostProcessor.LOKI_ENABLED_PROFILE,
                LokiEnvironmentPostProcessor.LOKI_AUTH_PROFILE
        );
    }

    @Test
    void shouldNotDuplicatePushPathWhenAlreadyPresent() {
        assertThat(LokiEnvironmentPostProcessor.normalizePushUrl("http://loki:3100/loki/api/v1/push"))
                .isEqualTo("http://loki:3100/loki/api/v1/push");
    }

    @Test
    void shouldPreferExplicitLokiEnvOverSpringProfile() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("dev");
        env.getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "loki.env", "PROD",
                "loki.url", "http://loki:3100"
        )));

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("loki.env")).isEqualTo("prd");
        assertThat(env.getActiveProfiles())
                .contains(LokiEnvironmentPostProcessor.LOKI_ENABLED_PROFILE)
                .doesNotContain(LokiEnvironmentPostProcessor.LOKI_AUTH_PROFILE);
    }
}
