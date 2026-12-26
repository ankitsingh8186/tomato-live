package com.tomato.live.order;

import com.tomato.live.common.CurrentActor;
import com.tomato.live.tracking.TrackingService;
import com.tomato.live.location.LocationService;
import com.tomato.live.location.RiderLocation;
import java.util.HashMap;
import java.util.Map;
import com.tomato.live.user.Role;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@RestController
@RequestMapping("/api")
public class OrderController {
    private final OrderService orders;
    private final OrderStatusService statusService;
    private final RestaurantProfileRepository restaurantProfiles;
    private final TrackingService tracking;
    private final LocationService locations;

    public OrderController(OrderService orders, OrderStatusService statusService,
                           RestaurantProfileRepository restaurantProfiles, TrackingService tracking, LocationService locations) {
        this.orders = orders; this.statusService = statusService;
        this.restaurantProfiles = restaurantProfiles; this.tracking = tracking; this.locations = locations;
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse create(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                @Valid @RequestBody CreateOrderRequest request) {
        CurrentActor.requireRole(Role.CUSTOMER);
        return orders.create(idempotencyKey, request);
    }

    @PostMapping("/orders/{id}/status")
    public OrderResponse updateStatus(@PathVariable UUID id, @Valid @RequestBody StatusUpdateRequest request) {
        return statusService.update(id, request);
    }

    @GetMapping("/orders/{id}")
    public OrderResponse get(@PathVariable UUID id) { return orders.get(id); }

    @GetMapping(value = "/orders/{id}/track", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter track(@PathVariable UUID id) {
        OrderResponse snapshot = orders.get(id);
        Map<String, Object> initial = new HashMap<>();
        initial.put("order", snapshot);
        if (snapshot.riderId() != null) {
            RiderLocation riderLocation = locations.latest(snapshot.riderId());
            if (riderLocation != null) initial.put("riderLocation", riderLocation);
            if (riderLocation != null && snapshot.deliveryLat() != null && snapshot.deliveryLng() != null) {
                initial.put("etaMinutes", locations.estimateEtaMinutes(riderLocation.lat(), riderLocation.lng(), snapshot.deliveryLat(), snapshot.deliveryLng()));
            }
        }
        initial.put("asOf", java.time.Instant.now());
        return tracking.subscribe(id, initial);
    }

    @PutMapping("/restaurants/{id}/location")
    public RestaurantProfile updateRestaurantLocation(@PathVariable UUID id, @Valid @RequestBody RestaurantLocationRequest request) {
        CurrentActor.requireRole(Role.RESTAURANT);
        if (!CurrentActor.id().equals(id) && !CurrentActor.hasRole(Role.ADMIN))
            throw com.tomato.live.common.ApiException.forbidden("Restaurants can only update their own location");
        RestaurantProfile profile = restaurantProfiles.findById(id).orElseGet(() -> new RestaurantProfile(id, request.lat(), request.lng()));
        profile.setLat(request.lat()); profile.setLng(request.lng());
        return restaurantProfiles.save(profile);
    }
}
