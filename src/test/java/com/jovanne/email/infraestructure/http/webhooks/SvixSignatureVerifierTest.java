package com.jovanne.email.infraestructure.http.webhooks;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class SvixSignatureVerifierTest {

    private static final byte[] RAW_SECRET = "super-secret-webhook-key-1234567".getBytes(StandardCharsets.UTF_8);
    private static final String WHSEC_SECRET = "whsec_" + Base64.getEncoder().encodeToString(RAW_SECRET);
    private static final Instant FIXED_NOW = Instant.ofEpochSecond(1_700_000_000L);
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void shouldAcceptValidSvixSignature() throws Exception {
        SvixSignatureVerifier verifier = new SvixSignatureVerifier(WHSEC_SECRET, "prd", FIXED_CLOCK);
        String svixId = "msg_123";
        String timestamp = String.valueOf(FIXED_NOW.getEpochSecond());
        String payload = "{\"type\":\"email.delivered\"}";
        String signature = "v1," + computeSignature(svixId, timestamp, payload);

        assertThat(verifier.verify(svixId, timestamp, signature, payload)).isTrue();
    }

    @Test
    void shouldAcceptWhenOneOfRotatedSignaturesMatches() throws Exception {
        SvixSignatureVerifier verifier = new SvixSignatureVerifier(WHSEC_SECRET, "prd", FIXED_CLOCK);
        String svixId = "msg_456";
        String timestamp = String.valueOf(FIXED_NOW.getEpochSecond());
        String payload = "{\"type\":\"email.bounced\"}";
        String validSig = "v1," + computeSignature(svixId, timestamp, payload);
        String header = "v1,assinaturaAntigaInvalida== " + validSig;

        assertThat(verifier.verify(svixId, timestamp, header, payload)).isTrue();
    }

    @Test
    void shouldRejectTamperedPayloadOrInvalidSignature() {
        SvixSignatureVerifier verifier = new SvixSignatureVerifier(WHSEC_SECRET, "prd", FIXED_CLOCK);
        String timestamp = String.valueOf(FIXED_NOW.getEpochSecond());

        assertThat(verifier.verify("msg_1", timestamp, "v1,invalida==", "{\"type\":\"email.delivered\"}")).isFalse();
    }

    @Test
    void shouldRejectExpiredTimestampOutsideFiveMinuteWindow() throws Exception {
        SvixSignatureVerifier verifier = new SvixSignatureVerifier(WHSEC_SECRET, "prd", FIXED_CLOCK);
        String svixId = "msg_old";
        String expiredTimestamp = String.valueOf(FIXED_NOW.getEpochSecond() - 400);
        String payload = "{\"type\":\"email.delivered\"}";
        String signature = "v1," + computeSignature(svixId, expiredTimestamp, payload);

        assertThat(verifier.verify(svixId, expiredTimestamp, signature, payload)).isFalse();
    }

    @Test
    void shouldAllowBypassOnlyInDevWhenSecretIsBlankAndRejectInProd() {
        SvixSignatureVerifier devVerifier = new SvixSignatureVerifier("", "dev", FIXED_CLOCK);
        SvixSignatureVerifier prdVerifier = new SvixSignatureVerifier("", "prd", FIXED_CLOCK);

        assertThat(devVerifier.verify(null, null, null, "{}")).isTrue();
        assertThat(prdVerifier.verify(null, null, null, "{}")).isFalse();
    }

    private static String computeSignature(String svixId, String timestamp, String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(RAW_SECRET, "HmacSHA256"));
        byte[] hash = mac.doFinal((svixId + "." + timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(hash);
    }
}
