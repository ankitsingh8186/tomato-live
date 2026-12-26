package com.tomato.live.support;

import com.tomato.live.common.CurrentActor;
import com.tomato.live.location.RiderLocation;
import com.tomato.live.order.OrderEntity;
import com.tomato.live.user.Role;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class SupportService {
    private final OrderSupportTools tools;
    private final AiNarrativeService ai;
    public SupportService(OrderSupportTools tools, AiNarrativeService ai) { this.tools = tools; this.ai = ai; }

    public SupportResponse ask(SupportRequest request) {
        CurrentActor.requireRole(Role.CUSTOMER);
        boolean admin = CurrentActor.hasRole(Role.ADMIN);
        OrderEntity order = tools.lookupOrder(request.orderId(), CurrentActor.id(), admin);
        DelayReason reason = tools.classifyDelay(order);
        RiderLocation rider = tools.lookupAssignedRiderLocation(order.getId());
        Long eta = null;
        String answer;
        String question = request.question().toLowerCase();

        if (question.contains("where") || question.contains("track") || question.contains("status")) {
            if (order.getStatus() == com.tomato.live.order.OrderStatus.DELIVERED) {
                answer = "The order is marked DELIVERED in the order system.";
            } else if (order.getStatus() == com.tomato.live.order.OrderStatus.CANCELLED) {
                answer = "The order is marked CANCELLED in the order system.";
            } else if (rider != null && rider.online()) {
                if (order.getDeliveryLat() != null && order.getDeliveryLng() != null) {
                    eta = tools.lookupAssignedRiderLocation(order.getId()) == null ? null :
                            (long) Math.max(1, Math.ceil(distanceToDestination(rider.lat(), rider.lng(), order.getDeliveryLat(), order.getDeliveryLng()) / 20.0 * 60.0) + 2);
                }
                answer = "Your order is " + order.getStatus() + ". The assigned rider's latest location is "
                        + round(rider.lat()) + ", " + round(rider.lng()) + "." + (eta == null ? " ETA is unavailable because no delivery coordinates were supplied." : " Estimated arrival: about " + eta + " minutes.");
            } else {
                answer = "Your order is " + order.getStatus() + ". No current rider location is available yet.";
            }
        } else if (question.contains("late") || question.contains("delay") || question.contains("why")) {
            answer = switch (reason) {
                case PAYMENT_PENDING -> "The order is waiting for confirmed payment. The order has not been accepted yet.";
                case RESTAURANT_CONFIRMATION -> "The order is still awaiting restaurant confirmation. This is based on the order timestamps.";
                case RESTAURANT_PREPARATION -> "The restaurant preparation stage has exceeded the 20-minute operational threshold.";
                case DISPATCH_SUPPLY -> "The order is ready, but dispatch has not secured a rider within the 5-minute threshold.";
                case RIDER_TRAVEL -> "The order has been picked up and the rider travel stage has exceeded the 30-minute threshold.";
                case NOT_CURRENTLY_LATE -> "The current order data does not show a delay beyond the configured operational thresholds.";
                case INSUFFICIENT_DATA -> "There is not enough timestamp data to identify a delay reason.";
            };
        } else {
            answer = "I can answer order status, rider location and delay questions. Please ask about where the order is or why it is late.";
        }
        SupportResponse verified = new SupportResponse(order.getId(), order.getStatus(), answer, reason, eta,
                List.of("lookup_order", "classify_delay", "lookup_assigned_rider_location"), Instant.now());
        String phrased = ai.phrase(request.question(), verified).orElse(answer);
        return new SupportResponse(verified.orderId(), verified.orderStatus(), phrased, verified.delayReason(),
                verified.etaMinutes(), verified.toolsCalled(), verified.dataAsOf());
    }

    private double distanceToDestination(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1), dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 6371.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
    private double round(double value) { return Math.round(value * 100000.0) / 100000.0; }
}
