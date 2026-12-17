package com.jovanne.email.infraestructure.observability;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class LokiEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String LOKI_ENABLED_PROFILE = "loki-enabled";
    static final String LOKI_AUTH_PROFILE = "loki-auth";
    private static final String LOKI_PUSH_PATH = "/loki/api/v1/push";
    private static final String PROPERTY_SOURCE_NAME = "lokiNormalizedProperties";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String normalizedEnv = resolveLokiEnv(environment);
        String rawUrl = firstNonBlank(environment.getProperty("loki.url"), environment.getProperty("LOKI_URL"));
        String username = firstNonBlank(environment.getProperty("loki.username"), environment.getProperty("LOKI_USERNAME"));

        if (!isLocalOrTestEnvironment(normalizedEnv) && !StringUtils.hasText(rawUrl)) {
            throw new IllegalStateException(
                    "Configuração 'LOKI_URL' (loki.url) não informada para o ambiente '" + normalizedEnv + "'."
            );
        }

        Map<String, Object> props = new HashMap<>();
        props.put("loki.env", normalizedEnv);

        if (StringUtils.hasText(rawUrl)) {
            props.put("loki.push-url", normalizePushUrl(rawUrl));
            props.put("loki.enabled", true);
            environment.addActiveProfile(LOKI_ENABLED_PROFILE);
            if (StringUtils.hasText(username)) {
                environment.addActiveProfile(LOKI_AUTH_PROFILE);
            }
        } else {
            props.put("loki.push-url", "");
            props.put("loki.enabled", false);
        }

        environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE_NAME, props));
    }

    static String resolveLokiEnv(ConfigurableEnvironment environment) {
        String configuredEnv = firstNonBlank(environment.getProperty("loki.env"), environment.getProperty("LOKI_ENV"));
        if (StringUtils.hasText(configuredEnv)) {
            return normalizeEnvName(configuredEnv);
        }

        String[] activeProfiles = environment.getActiveProfiles();
        for (String profile : activeProfiles) {
            if (!LOKI_ENABLED_PROFILE.equals(profile) && !LOKI_AUTH_PROFILE.equals(profile)) {
                return normalizeEnvName(profile);
            }
        }

        return "dev";
    }

    static String normalizeEnvName(String raw) {
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "production", "prod", "prd" -> "prd";
            case "staging", "homolog", "homologation", "hml", "preview" -> "hml";
            case "development", "dev", "default", "local" -> "dev";
            case "test" -> "test";
            default -> raw.trim().toLowerCase(Locale.ROOT);
        };
    }

    static String normalizePushUrl(String rawUrl) {
        String trimmed = rawUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        if (trimmed.endsWith(LOKI_PUSH_PATH)) {
            return trimmed;
        }
        return trimmed + LOKI_PUSH_PATH;
    }

    private static boolean isLocalOrTestEnvironment(String normalizedEnv) {
        return "dev".equals(normalizedEnv) || "test".equals(normalizedEnv);
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value;
            }
        }
        return null;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
