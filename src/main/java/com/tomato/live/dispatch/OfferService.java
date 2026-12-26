package com.tomato.live.dispatch;

import com.tomato.live.common.ApiException;
import com.tomato.live.common.CurrentActor;
import com.tomato.live.order.OrderEntity;
import com.tomato.live.order.OrderRepository;
import com.tomato.live.order.OrderStatus;
import com.tomato.live.rider.Rider;
import com.tomato.live.rider.RiderRepository;
import com.tomato.live.tracking.TrackingService;
import com.tomato.live.user.Role;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class OfferService {
    private final RiderOfferRepository offers;
    private final OrderRepository orders;
    private final RiderRepository riders;
    private final RiderAssignmentRepository assignments;
    private final ApplicationEventPublisher events;
    private final TrackingService tracking;

    public OfferService(RiderOfferRepository offers, OrderRepository orders, RiderRepository riders,
                        RiderAssignmentRepository assignments, ApplicationEventPublisher events, TrackingService tracking) {
        this.offers = offers; this.orders = orders; this.riders = riders; this.assignments = assignments;
        this.events = events; this.tracking = tracking;
    }

    @Transactional(readOnly = true)
    public List<OfferView> list(UUID riderId) {
        if (!CurrentActor.id().equals(riderId) && !CurrentActor.hasRole(Role.ADMIN)) throw ApiException.forbidden("You can only view your own offers");
        return offers.findByRiderIdAndStatusAndExpiresAtAfter(riderId, OfferStatus.PENDING, Instant.now())
                .stream().map(o -> new OfferView(o.getId(), o.getOrderId())).toList();
    }

    @Transactional
    public void accept(UUID riderId, UUID offerId) {
        if (!CurrentActor.id().equals(riderId) && !CurrentActor.hasRole(Role.ADMIN)) throw ApiException.forbidden("You can only accept your own offers");
        // Read the order ID first, then acquire locks in the same order as dispatch/cancellation: order -> offer -> rider.
        RiderOffer observed = offers.findById(offerId).orElseThrow(() -> ApiException.notFound("Offer was not found"));
        if (!observed.getRiderId().equals(riderId)) throw ApiException.forbidden("Offer belongs to a different rider");
        OrderEntity order = orders.findLockedById(observed.getOrderId()).orElseThrow(() -> ApiException.notFound("Order was not found"));
        RiderOffer offer = offers.findLockedById(offerId).orElseThrow(() -> ApiException.notFound("Offer was not found"));
        if (!offer.getRiderId().equals(riderId) || !offer.getOrderId().equals(order.getId()))
            throw ApiException.conflict("Offer changed while being accepted");
        if (offer.getStatus() != OfferStatus.PENDING) throw ApiException.conflict("Offer is no longer pending");
        if (!Instant.now().isBefore(offer.getExpiresAt())) throw ApiException.conflict("Offer has expired; late acceptance is rejected");
        if (order.getStatus() != OrderStatus.READY) throw ApiException.conflict("Order is no longer ready for dispatch");
        if (assignments.existsByOrderId(order.getId())) throw ApiException.conflict("Order has already been assigned");

        Rider rider = riders.findLockedById(riderId).orElseThrow(() -> ApiException.notFound("Rider was not found"));
        offer.setStatus(OfferStatus.ACCEPTED); offer.setRespondedAt(Instant.now()); offers.save(offer);
        assignments.save(new RiderAssignment(order.getId(), riderId));

        // Defensive cleanup: release any other still-pending reservation for this order.
        for (RiderOffer candidate : offers.findByOrderIdAndStatus(order.getId(), OfferStatus.PENDING)) {
            if (candidate.getId().equals(offerId)) continue;
            RiderOffer other = offers.findLockedById(candidate.getId()).orElse(null);
            if (other == null || other.getStatus() != OfferStatus.PENDING) continue;
            other.setStatus(OfferStatus.CANCELLED); other.setRespondedAt(Instant.now()); offers.save(other);
            riders.findLockedById(other.getRiderId()).ifPresent(otherRider -> {
                otherRider.setActiveLoad(Math.max(0, otherRider.getActiveLoad() - 1)); riders.save(otherRider);
            });
        }
        tracking.publish(order.getId(), "rider_assigned", java.util.Map.of("orderId", order.getId(), "riderId", riderId, "status", "READY"));
    }
}

