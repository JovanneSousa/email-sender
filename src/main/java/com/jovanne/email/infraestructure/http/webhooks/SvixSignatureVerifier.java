package com.jovanne.email.infraestructure.http.webhooks;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Base64;

@Slf4j
@Component
public class SvixSignatureVerifier {

    private static final String SECRET_PREFIX = "whsec_";
    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final long MAX_TOLERANCE_SECONDS = 300L;

    private final String webhookSecret;
    private final String environment;
    private final Clock clock;

    @Autowired
    public SvixSignatureVerifier(
            @Value("${resend.webhook.secret:}") String webhookSecret,
            @Value("${loki.env:dev}") String environment) {
        this(webhookSecret, environment, Clock.systemUTC());
    }

    SvixSignatureVerifier(String webhookSecret, String environment, Clock clock) {
        this.webhookSecret = webhookSecret;
        this.environment = environment;
        this.clock = clock;
    }

    public boolean verify(String svixId, String svixTimestamp, String svixSignature, String rawPayload) {
        if (!StringUtils.hasText(webhookSecret)) {
            if ("dev".equalsIgnoreCase(environment) || "test".equalsIgnoreCase(environment)) {
                log.warn("RESEND_WEBHOOK_SECRET não configurado em ambiente '{}' — validação Svix ignorada localmente.", environment);
                return true;
            }
            log.error("RESEND_WEBHOOK_SECRET não configurado em ambiente '{}' — webhook rejeitado.", environment);
            return false;
        }

        if (!StringUtils.hasText(svixId)
                || !StringUtils.hasText(svixTimestamp)
                || !StringUtils.hasText(svixSignature)
                || rawPayload == null) {
            return false;
        }

        long timestampSeconds;
        try {
            timestampSeconds = Long.parseLong(svixTimestamp.trim());
        } catch (NumberFormatException ex) {
            return false;
        }

        long nowSeconds = clock.instant().getEpochSecond();
        if (Math.abs(nowSeconds - timestampSeconds) > MAX_TOLERANCE_SECONDS) {
            log.warn("Webhook Resend rejeitado por timestamp fora da janela de 5 min | svixId={}", svixId);
            return false;
        }

        try {
            byte[] secretBytes = decodeSecret(webhookSecret);
            String signedContent = svixId + "." + svixTimestamp.trim() + "." + rawPayload;
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secretBytes, HMAC_SHA256));
            byte[] expectedHash = mac.doFinal(signedContent.getBytes(StandardCharsets.UTF_8));
            byte[] expectedBase64 = Base64.getEncoder().encode(expectedHash);

            for (String candidate : svixSignature.trim().split("\\s+")) {
                String[] parts = candidate.split(",", 2);
                if (parts.length == 2 && "v1".equals(parts[0])) {
                    byte[] providedBytes = parts[1].getBytes(StandardCharsets.UTF_8);
                    if (MessageDigest.isEqual(expectedBase64, providedBytes)) {
                        return true;
                    }
                }
            }
            return false;
        } catch (Exception ex) {
            log.error("Erro ao validar assinatura Svix | svixId={}", svixId, ex);
            return false;
        }
    }

    private static byte[] decodeSecret(String rawSecret) {
        String clean = rawSecret.trim();
        if (clean.startsWith(SECRET_PREFIX)) {
            clean = clean.substring(SECRET_PREFIX.length());
        }
        return Base64.getDecoder().decode(clean);
    }
}
