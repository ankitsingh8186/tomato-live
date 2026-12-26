package com.tomato.live.dispatch;

import com.tomato.live.location.LocationService;
import com.tomato.live.order.OrderEntity;
import com.tomato.live.order.OrderRepository;
import com.tomato.live.order.OrderStatus;
import com.tomato.live.order.RestaurantProfile;
import com.tomato.live.order.RestaurantProfileRepository;
import com.tomato.live.rider.Rider;
import com.tomato.live.rider.RiderRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Service
public class DispatchService {
    private final OrderRepository orders;
    private final RestaurantProfileRepository restaurants;
    private final RiderRepository riders;
    private final RiderOfferRepository offers;
    private final RiderAssignmentRepository assignments;
    private final LocationService locations;
    private final long offerTimeoutSeconds;
    private final double radiusKm;

    public DispatchService(OrderRepository orders, RestaurantProfileRepository restaurants, RiderRepository riders,
                           RiderOfferRepository offers, RiderAssignmentRepository assignments, LocationService locations,
                           @Value("${app.dispatch.offer-timeout-seconds:30}") long offerTimeoutSeconds,
                           @Value("${app.dispatch.radius-km:5}") double radiusKm) {
        this.orders = orders; this.restaurants = restaurants; this.riders = riders; this.offers = offers;
        this.assignments = assignments; this.locations = locations; this.offerTimeoutSeconds = offerTimeoutSeconds; this.radiusKm = radiusKm;
    }

    @Transactional
    public void dispatch(UUID orderId) {
        OrderEntity order = orders.findLockedById(orderId).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.READY) return;
        if (assignments.existsByOrderId(orderId) || offers.existsByOrderIdAndStatus(orderId, OfferStatus.PENDING)) return;
        RestaurantProfile restaurant = restaurants.findById(order.getRestaurantId()).orElse(null);
        if (restaurant == null || restaurant.getLat() == null || restaurant.getLng() == null) return;

        Set<UUID> alreadyTried = new HashSet<>();
        offers.findByOrderId(orderId).forEach(offer -> alreadyTried.add(offer.getRiderId()));
        for (UUID riderId : locations.nearbyRiders(restaurant.getLat(), restaurant.getLng(), radiusKm)) {
            if (alreadyTried.contains(riderId)) continue;
            Rider rider = riders.findLockedById(riderId).orElse(null);
            if (rider == null || rider.getActiveLoad() >= rider.getCapacity()) continue;
            // Reserve capacity in the same transaction that creates the offer. Parallel orders lock this rider row.
            rider.setActiveLoad(rider.getActiveLoad() + 1);
            riders.save(rider);
            offers.save(new RiderOffer(orderId, riderId, Instant.now().plusSeconds(offerTimeoutSeconds)));
            return;
        }
        // Recovery scheduler re-enqueues READY orders when riders come online or gain capacity.
    }
}
