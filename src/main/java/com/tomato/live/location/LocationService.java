package com.tomato.live.location;

import com.tomato.live.dispatch.AssignmentStatus;
import com.tomato.live.dispatch.RiderAssignment;
import com.tomato.live.dispatch.RiderAssignmentRepository;
import com.tomato.live.order.OrderEntity;
import com.tomato.live.order.OrderRepository;
import com.tomato.live.tracking.TrackingService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class LocationService {
    private static final String GEO_KEY = "tomato:riders:geo";
    private final StringRedisTemplate redis;
    private final RiderAssignmentRepository assignments;
    private final OrderRepository orders;
    private final TrackingService tracking;
    private final long silentSeconds;

    public LocationService(StringRedisTemplate redis, RiderAssignmentRepository assignments, OrderRepository orders,
                           TrackingService tracking, @Value("${app.rider.silent-seconds:60}") long silentSeconds) {
        this.redis = redis; this.assignments = assignments; this.orders = orders; this.tracking = tracking;
        this.silentSeconds = silentSeconds;
    }

    public void update(UUID riderId, double lat, double lng) {
        Instant now = Instant.now();
        redis.opsForGeo().add(GEO_KEY, new Point(lng, lat), riderId.toString());
        String metaKey = metaKey(riderId);
        redis.opsForHash().putAll(metaKey, Map.of(
                "lat", Double.toString(lat), "lng", Double.toString(lng), "last_seen", now.toString()));
        redis.expire(metaKey, Duration.ofSeconds(silentSeconds + 5));

        for (RiderAssignment assignment : assignments.findByRiderIdAndStatus(riderId, AssignmentStatus.ACTIVE)) {
            orders.findById(assignment.getOrderId()).ifPresent(order -> {
                Double targetLat = order.getDeliveryLat();
                Double targetLng = order.getDeliveryLng();
                if (targetLat == null || targetLng == null) {
                    // The order's delivery destination is optional; with no destination, ETA is intentionally unavailable.
                    tracking.publish(order.getId(), "rider_location", Map.of(
                            "riderId", riderId, "lat", lat, "lng", lng,
                            "status", order.getStatus().name(), "etaMinutes", -1));
                } else {
                    long eta = estimateEtaMinutes(lat, lng, targetLat, targetLng);
                    tracking.publish(order.getId(), "rider_location", Map.of(
                            "riderId", riderId, "lat", lat, "lng", lng,
                            "status", order.getStatus().name(), "etaMinutes", eta));
                }
            });
        }
    }

    public boolean isOnline(UUID riderId) {
        String key = metaKey(riderId);
        boolean online = false;
        if (Boolean.TRUE.equals(redis.hasKey(key))) {
            Object value = redis.opsForHash().get(key, "last_seen");
            if (value != null) {
                try { online = Instant.parse(value.toString()).isAfter(Instant.now().minusSeconds(silentSeconds)); }
                catch (Exception ignored) { online = false; }
            }
        }
        if (!online) redis.opsForGeo().remove(GEO_KEY, riderId.toString()); // lazy cleanup of expired GEO members
        return online;
    }

    public List<UUID> nearbyRiders(double lat, double lng, double radiusKm) {
        GeoResults<RedisGeoCommands.GeoLocation<String>> results = redis.opsForGeo().radius(
                GEO_KEY, new Circle(new Point(lng, lat), new Distance(radiusKm, Metrics.KILOMETERS)));
        if (results == null) return List.of();
        List<UUID> ids = new ArrayList<>();
        for (GeoResult<RedisGeoCommands.GeoLocation<String>> result : results) {
            try {
                UUID id = UUID.fromString(result.getContent().getName());
                if (isOnline(id)) ids.add(id);
            } catch (IllegalArgumentException ignored) { }
        }
        // GEO radius result order is not guaranteed unless sorted; sort by the latest stored coordinates.
        ids.sort((a, b) -> Double.compare(distanceKm(a, lat, lng), distanceKm(b, lat, lng)));
        return ids;
    }

    public RiderLocation latest(UUID riderId) {
        Map<?, ?> values = redis.opsForHash().entries(metaKey(riderId));
        if (values.isEmpty()) return null;
        try {
            Instant lastSeen = Instant.parse(values.get("last_seen").toString());
            return new RiderLocation(riderId, Double.parseDouble(values.get("lat").toString()),
                    Double.parseDouble(values.get("lng").toString()), lastSeen, isOnline(riderId));
        } catch (Exception ex) { return null; }
    }

    public long estimateEtaMinutes(double fromLat, double fromLng, double toLat, double toLng) {
        double distanceKm = haversineKm(fromLat, fromLng, toLat, toLng);
        // Conservative city average of 20 km/h, plus a small 2-minute pickup/traffic buffer.
        return Math.max(1, (long) Math.ceil(distanceKm / 20.0 * 60.0) + 2);
    }

    private double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double earthRadiusKm = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return earthRadiusKm * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }


    private double distanceKm(UUID riderId, double targetLat, double targetLng) {
        RiderLocation rider = latest(riderId);
        return rider == null ? Double.MAX_VALUE : haversineKm(targetLat, targetLng, rider.lat(), rider.lng());
    }

    private String metaKey(UUID riderId) { return "tomato:rider:meta:" + riderId; }
}
