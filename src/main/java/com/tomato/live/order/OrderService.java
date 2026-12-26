package com.tomato.live.order;

import com.tomato.live.common.ApiException;
import com.tomato.live.common.CurrentActor;
import com.tomato.live.dispatch.AssignmentStatus;
import com.tomato.live.dispatch.RiderAssignmentRepository;
import com.tomato.live.payment.Payment;
import com.tomato.live.payment.PaymentRepository;
import com.tomato.live.user.AppUserRepository;
import com.tomato.live.user.Role;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final RestaurantProfileRepository restaurants;
    private final CustomerProfileRepository customers;
    private final AppUserRepository users;
    private final PaymentRepository payments;
    private final RiderAssignmentRepository assignments;
    private final JdbcTemplate jdbc;

    public OrderService(OrderRepository orders, RestaurantProfileRepository restaurants, CustomerProfileRepository customers, AppUserRepository users,
                        PaymentRepository payments, RiderAssignmentRepository assignments, JdbcTemplate jdbc) {
        this.orders = orders; this.restaurants = restaurants; this.customers = customers; this.users = users; this.payments = payments;
        this.assignments = assignments; this.jdbc = jdbc;
    }

    @Transactional
    public OrderResponse create(String idempotencyKey, CreateOrderRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 180)
            throw ApiException.badRequest("Idempotency-Key header is required and must be at most 180 characters");
        UUID customerId = CurrentActor.id();
        if (!restaurants.existsById(request.restaurantId())) throw ApiException.notFound("Restaurant was not found");
        var restaurantUser = users.findById(request.restaurantId()).orElseThrow(() -> ApiException.notFound("Restaurant was not found"));
        if (restaurantUser.getRole() != Role.RESTAURANT) throw ApiException.badRequest("restaurantId must identify a restaurant account");
        String requestHash = hash(customerId + "|" + request.restaurantId() + "|" + request.total().stripTrailingZeros().toPlainString()
                + "|" + request.deliveryLat() + "|" + request.deliveryLng());
        UUID generatedOrderId = UUID.randomUUID();
        int inserted = jdbc.update("insert into idempotency_keys (idempotency_key, request_hash, order_id) values (?, ?, ?) on conflict (idempotency_key) do nothing",
                idempotencyKey, requestHash, generatedOrderId);
        if (inserted == 0) {
            var existing = jdbc.queryForMap("select request_hash, order_id from idempotency_keys where idempotency_key = ?", idempotencyKey);
            if (!requestHash.equals(existing.get("request_hash"))) throw ApiException.conflict("Idempotency-Key was already used with a different request");
            UUID existingId = (UUID) existing.get("order_id");
            OrderEntity existingOrder = orders.findById(existingId).orElseThrow(() -> ApiException.conflict("Idempotent order is not available yet; retry the request"));
            return response(existingOrder);
        }

        OrderEntity order = new OrderEntity();
        order.setId(generatedOrderId); order.setCustomerId(customerId); order.setRestaurantId(request.restaurantId());
        order.setTotal(request.total()); order.setStatus(OrderStatus.PLACED); order.setPaymentStatus(PaymentStatus.PENDING);
        CustomerProfile customerProfile = customers.findById(customerId).orElse(null);
        order.setDeliveryLat(request.deliveryLat() != null ? request.deliveryLat() : customerProfile == null ? null : customerProfile.getLat());
        order.setDeliveryLng(request.deliveryLng() != null ? request.deliveryLng() : customerProfile == null ? null : customerProfile.getLng());
        orders.save(order);
        payments.save(new Payment(order.getId(), order.getTotal()));
        return response(order);
    }

    @Transactional(readOnly = true)
    public OrderResponse get(UUID orderId) {
        OrderEntity order = orders.findById(orderId).orElseThrow(() -> ApiException.notFound("Order was not found"));
        boolean allowed = order.getCustomerId().equals(CurrentActor.id()) || order.getRestaurantId().equals(CurrentActor.id()) || CurrentActor.hasRole(Role.ADMIN);
        var assignment = assignments.findByOrderIdAndStatus(orderId, AssignmentStatus.ACTIVE).orElse(null);
        allowed = allowed || (assignment != null && assignment.getRiderId().equals(CurrentActor.id()));
        if (!allowed) throw ApiException.forbidden("You cannot access this order");
        return response(order);
    }

    @Transactional(readOnly = true)
    public OrderEntity getEntityForSupport(UUID orderId) {
        OrderEntity order = orders.findById(orderId).orElseThrow(() -> ApiException.notFound("Order was not found"));
        boolean allowed = order.getCustomerId().equals(CurrentActor.id()) || CurrentActor.hasRole(Role.ADMIN);
        if (!allowed) throw ApiException.forbidden("You cannot access this order");
        return order;
    }

    public OrderResponse response(OrderEntity order) {
        UUID riderId = assignments.findByOrderIdAndStatus(order.getId(), AssignmentStatus.ACTIVE)
                .map(a -> a.getRiderId()).orElse(null);
        return new OrderResponse(order.getId(), order.getStatus(), order.getTotal(), order.getPaymentStatus(),
                order.getRestaurantId(), riderId, order.getCreatedAt(), order.getDeliveryLat(), order.getDeliveryLng());
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
}
