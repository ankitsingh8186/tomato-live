package com.tomato.live.payment;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class WebhookSignatureVerifierTest {
    private final WebhookSignatureVerifier verifier = new WebhookSignatureVerifier();
    private static final String SECRET = "whsec_aiopen_r2_test";

    @Test
    void acceptsValidSignatureForRawBody() throws Exception {
        String body = "{\"id\":\"evt_1\",\"type\":\"payment.succeeded\"}";
        long timestamp = Instant.now().getEpochSecond();
        String signature = sign(timestamp, body);
        assertTrue(verifier.verify(signature, body, SECRET, 300));
    }

    @Test
    void rejectsTamperedBody() throws Exception {
        String body = "{\"id\":\"evt_1\"}";
        long timestamp = Instant.now().getEpochSecond();
        assertFalse(verifier.verify(sign(timestamp, body), body + " ", SECRET, 300));
    }

    @Test
    void rejectsOldTimestamp() throws Exception {
        String body = "{}";
        long timestamp = Instant.now().minusSeconds(900).getEpochSecond();
        assertFalse(verifier.verify(sign(timestamp, body), body, SECRET, 300));
    }

    private String sign(long timestamp, String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] result = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
        return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(result);
    }
}
