package com.tomato.live.payment;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentWebhookController {
    private final PaymentWebhookService service;
    public PaymentWebhookController(PaymentWebhookService service) { this.service = service; }

    @PostMapping(value = "/webhook", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> webhook(@RequestHeader(value = "X-Signature", required = false) String signature,
                                       @RequestBody String rawBody) {
        return service.process(signature, rawBody);
    }
}
