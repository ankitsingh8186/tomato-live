package com.tomato.live.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.common.ApiException;
import com.tomato.live.order.OrderEntity;
import com.tomato.live.order.OrderRepository;
import com.tomato.live.order.PaymentStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class PaymentWebhookService {
    private final WebhookSignatureVerifier verifier;
    private final PaymentEventRepository events;
    private final PaymentRepository payments;
    private final OrderRepository orders;
    private final ObjectMapper mapper;
    private final String secret;
    private final long toleranceSeconds;

    public PaymentWebhookService(WebhookSignatureVerifier verifier, PaymentEventRepository events,
                                 PaymentRepository payments, OrderRepository orders, ObjectMapper mapper,
                                 @Value("${app.webhook.secret}") String secret,
                                 @Value("${app.webhook.tolerance-seconds:300}") long toleranceSeconds) {
        this.verifier = verifier; this.events = events; this.payments = payments; this.orders = orders;
        this.mapper = mapper; this.secret = secret; this.toleranceSeconds = toleranceSeconds;
    }

    @Transactional
    public Map<String, Object> process(String signature, String rawBody) {
        if (!verifier.verify(signature, rawBody, secret, toleranceSeconds))
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid or expired payment signature");
        final JsonNode root;
        try { root = mapper.readTree(rawBody); }
        catch (Exception ex) { throw ApiException.badRequest("Webhook body is not valid JSON"); }
        String eventId = text(root, "id");
        String type = text(root, "type");
        if (eventId == null || eventId.isBlank() || type == null) throw ApiException.badRequest("Webhook id and type are required");
        if (!"payment.succeeded".equals(type)) throw ApiException.badRequest("Unsupported payment webhook type");
        JsonNode data = root.path("data");
        String orderText = text(data, "order_id");
        if (orderText == null) throw ApiException.badRequest("data.order_id is required");
        UUID orderId;
        BigDecimal amount;
        try {
            orderId = UUID.fromString(orderText);
            amount = data.path("amount").decimalValue();
            if (!data.path("amount").isNumber()) throw new IllegalArgumentException();
        } catch (Exception ex) { throw ApiException.badRequest("Invalid order_id or amount"); }

        OrderEntity order = orders.findLockedById(orderId).orElseThrow(() -> ApiException.notFound("Order was not found"));
        Payment payment = payments.findByOrderId(orderId).orElseThrow(() -> ApiException.notFound("Payment was not found"));
        if (payment.getStatus() == PaymentStatus.SUCCEEDED) throw ApiException.conflict("Payment has already been processed");
        if (payment.getAmount().compareTo(amount) != 0 || order.getTotal().compareTo(amount) != 0)
            throw ApiException.conflict("Webhook amount does not match the order total");
        if (events.existsById(eventId)) throw ApiException.conflict("Webhook event has already been processed");

        try {
            events.saveAndFlush(new PaymentEvent(eventId, type));
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict("Webhook event has already been processed");
        }
        payment.setStatus(PaymentStatus.SUCCEEDED);
        payment.setProviderReference(eventId);
        payment.setPaidAt(Instant.now());
        payments.save(payment);
        order.setPaymentStatus(PaymentStatus.SUCCEEDED);
        orders.save(order);
        PaymentEvent event = events.findById(eventId).orElseThrow();
        event.setProcessed(true);
        events.save(event);
        return Map.of("received", true, "processed", true, "event_id", eventId, "order_id", orderId);
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
