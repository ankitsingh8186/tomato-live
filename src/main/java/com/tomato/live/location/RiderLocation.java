package com.tomato.live.location;

import java.time.Instant;
import java.util.UUID;

public record RiderLocation(UUID riderId, double lat, double lng, Instant lastSeen, boolean online) { }
