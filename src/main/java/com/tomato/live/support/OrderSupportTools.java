package com.tomato.live.support;

import com.tomato.live.common.ApiException;
import com.tomato.live.location.LocationService;
import com.tomato.live.location.RiderLocation;
import com.tomato.live.order.OrderEntity;
import com.tomato.live.order.OrderRepository;
import com.tomato.live.order.OrderStatus;
import com.tomato.live.order.PaymentStatus;
import com.tomato.live.dispatch.AssignmentStatus;
import com.tomato.live.dispatch.RiderAssignment;
import com.tomato.live.dispatch.RiderAssignmentRepository;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Component
public class OrderSupportTools {
    private final OrderRepository orders;
    private final RiderAssignmentRepository assignments;
    private final LocationService locations;

    public OrderSupportTools(OrderRepository orders, RiderAssignmentRepository assignments, LocationService locations) {
        this.orders = orders; this.assignments = assignments; this.locations = locations;
    }

    public OrderEntity lookupOrder(UUID orderId, UUID customerId, boolean admin) {
        OrderEntity order = orders.findById(orderId).orElseThrow(() -> ApiException.notFound("Order was not found"));
        if (!admin && !order.getCustomerId().equals(customerId)) throw ApiException.forbidden("You cannot access this order");
        return order;
    }

    public RiderLocation lookupAssignedRiderLocation(UUID orderId) {
        RiderAssignment assignment = assignments.findByOrderIdAndStatus(orderId, AssignmentStatus.ACTIVE).orElse(null);
        return assignment == null ? null : locations.latest(assignment.getRiderId());
    }

    public DelayReason classifyDelay(OrderEntity order) {
        Instant now = Instant.now();
        if (order.getPaymentStatus() != PaymentStatus.SUCCEEDED) return DelayReason.PAYMENT_PENDING;
        return switch (order.getStatus()) {
            case PLACED -> Duration.between(order.getCreatedAt(), now).toMinutes() > 5
                    ? DelayReason.RESTAURANT_CONFIRMATION : DelayReason.NOT_CURRENTLY_LATE;
            case ACCEPTED -> order.getAcceptedAt() != null && Duration.between(order.getAcceptedAt(), now).toMinutes() > 20
                    ? DelayReason.RESTAURANT_PREPARATION : DelayReason.NOT_CURRENTLY_LATE;
            case READY -> order.getReadyAt() != null && Duration.between(order.getReadyAt(), now).toMinutes() > 5
                    ? DelayReason.DISPATCH_SUPPLY : DelayReason.NOT_CURRENTLY_LATE;
            case PICKED_UP -> order.getPickedUpAt() != null && Duration.between(order.getPickedUpAt(), now).toMinutes() > 30
                    ? DelayReason.RIDER_TRAVEL : DelayReason.NOT_CURRENTLY_LATE;
            case DELIVERED, CANCELLED -> DelayReason.NOT_CURRENTLY_LATE;
        };
    }
}
