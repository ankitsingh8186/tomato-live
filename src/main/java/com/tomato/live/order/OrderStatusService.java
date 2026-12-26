package com.tomato.live.order;

import com.tomato.live.common.ApiException;
import com.tomato.live.common.CurrentActor;
import com.tomato.live.dispatch.AssignmentStatus;
import com.tomato.live.dispatch.OfferStatus;
import com.tomato.live.dispatch.RiderAssignment;
import com.tomato.live.dispatch.RiderAssignmentRepository;
import com.tomato.live.dispatch.RiderOffer;
import com.tomato.live.dispatch.RiderOfferRepository;
import com.tomato.live.rider.Rider;
import com.tomato.live.rider.RiderRepository;
import com.tomato.live.user.Role;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class OrderStatusService {
    private final OrderRepository orders;
    private final RiderAssignmentRepository assignments;
    private final RiderOfferRepository offers;
    private final RiderRepository riders;
    private final ApplicationEventPublisher events;
    private final OrderService orderService;

    public OrderStatusService(OrderRepository orders, RiderAssignmentRepository assignments, RiderOfferRepository offers,
                              RiderRepository riders, ApplicationEventPublisher events, OrderService orderService) {
        this.orders = orders; this.assignments = assignments; this.offers = offers; this.riders = riders;
        this.events = events; this.orderService = orderService;
    }

    @Transactional
    public OrderResponse update(UUID orderId, StatusUpdateRequest request) {
        OrderEntity order = orders.findLockedById(orderId).orElseThrow(() -> ApiException.notFound("Order was not found"));
        OrderStatus next = request.status();
        if (next == order.getStatus()) return orderService.response(order);
        if (!order.getStatus().canTransitionTo(next)) throw ApiException.conflict("Illegal order transition: " + order.getStatus() + " -> " + next);
        Role actorRole = currentRole();
        UUID actorId = CurrentActor.id();

        switch (next) {
            case ACCEPTED -> {
                requireRestaurant(order, actorId, actorRole);
                if (order.getPaymentStatus() != PaymentStatus.SUCCEEDED) throw ApiException.conflict("Order cannot be accepted before payment succeeds");
                order.setAcceptedAt(Instant.now());
            }
            case READY -> {
                requireRestaurant(order, actorId, actorRole);
                order.setReadyAt(Instant.now());
            }
            case PICKED_UP -> {
                requireAssignedRider(orderId, actorId, actorRole);
                order.setPickedUpAt(Instant.now());
            }
            case DELIVERED -> {
                requireAssignedRider(orderId, actorId, actorRole);
                order.setDeliveredAt(Instant.now());
                releaseAssignment(orderId, AssignmentStatus.COMPLETED);
            }
            case CANCELLED -> {
                requireCancellationPermission(order, actorId, actorRole);
                order.setCancelledAt(Instant.now());
                cancelOffersAndAssignment(orderId);
            }
            default -> throw ApiException.conflict("Unsupported order status");
        }
        order.setStatus(next);
        orders.save(order);
        events.publishEvent(new OrderStatusChangedEvent(orderId, next));
        if (next == OrderStatus.READY) events.publishEvent(new OrderReadyEvent(orderId));
        return orderService.response(order);
    }

    private Role currentRole() {
        for (Role role : Role.values()) if (CurrentActor.hasRole(role)) return role;
        throw ApiException.forbidden("Unknown actor role");
    }

    private void requireRestaurant(OrderEntity order, UUID actorId, Role role) {
        if (role != Role.ADMIN && (role != Role.RESTAURANT || !order.getRestaurantId().equals(actorId)))
            throw ApiException.forbidden("Only the restaurant that owns this order can change this status");
    }

    private void requireAssignedRider(UUID orderId, UUID actorId, Role role) {
        if (role == Role.ADMIN) return;
        if (role != Role.RIDER || assignments.findByOrderIdAndStatus(orderId, AssignmentStatus.ACTIVE)
                .filter(a -> a.getRiderId().equals(actorId)).isEmpty())
            throw ApiException.forbidden("Only the assigned rider can change this status");
    }

    private void requireCancellationPermission(OrderEntity order, UUID actorId, Role role) {
        if (role == Role.ADMIN) return;
        if (role == Role.CUSTOMER && order.getCustomerId().equals(actorId)
                && (order.getStatus() == OrderStatus.PLACED || order.getStatus() == OrderStatus.ACCEPTED)) return;
        if (role == Role.RESTAURANT && order.getRestaurantId().equals(actorId)
                && (order.getStatus() == OrderStatus.PLACED || order.getStatus() == OrderStatus.ACCEPTED || order.getStatus() == OrderStatus.READY)) return;
        throw ApiException.forbidden("This actor cannot cancel the order in its current state");
    }

    private void cancelOffersAndAssignment(UUID orderId) {
        for (RiderOffer candidate : offers.findByOrderIdAndStatus(orderId, OfferStatus.PENDING)) {
            RiderOffer offer = offers.findLockedById(candidate.getId()).orElse(null);
            if (offer == null || offer.getStatus() != OfferStatus.PENDING) continue;
            offer.setStatus(OfferStatus.CANCELLED); offer.setRespondedAt(Instant.now()); offers.save(offer);
            riders.findLockedById(offer.getRiderId()).ifPresent(rider -> {
                rider.setActiveLoad(Math.max(0, rider.getActiveLoad() - 1)); riders.save(rider);
            });
        }
        releaseAssignment(orderId, AssignmentStatus.CANCELLED);
    }

    private void releaseAssignment(UUID orderId, AssignmentStatus finalStatus) {
        assignments.findByOrderIdAndStatus(orderId, AssignmentStatus.ACTIVE).ifPresent(assignment -> {
            Rider rider = riders.findLockedById(assignment.getRiderId()).orElse(null);
            if (rider != null) { rider.setActiveLoad(Math.max(0, rider.getActiveLoad() - 1)); riders.save(rider); }
            assignment.setStatus(finalStatus); assignment.setCompletedAt(Instant.now()); assignments.save(assignment);
        });
    }
}
