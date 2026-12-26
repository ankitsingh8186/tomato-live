package com.tomato.live.payment;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.Map;

@Component
public class WebhookSignatureVerifier {
    public boolean verify(String header, String rawBody, String secret, long toleranceSeconds) {
        if (header == null || rawBody == null || secret == null || secret.isBlank()) return false;
        Map<String, String> parts = new HashMap<>();
        for (String part : header.split(",")) {
            String[] pair = part.trim().split("=", 2);
            if (pair.length == 2) parts.put(pair[0], pair[1]);
        }
        try {
            long timestamp = Long.parseLong(parts.get("t"));
            String provided = parts.get("v1");
            long now = Instant.now().getEpochSecond();
            if (provided == null || timestamp < now - toleranceSeconds || timestamp > now + toleranceSeconds) return false;
            String signedPayload = timestamp + "." + rawBody;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(signedPayload.getBytes(StandardCharsets.UTF_8));
            byte[] actual = HexFormat.of().parseHex(provided);
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception ex) {
            return false;
        }
    }
}
