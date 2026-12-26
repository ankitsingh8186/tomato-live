package com.tomato.live.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderResponse(UUID id, OrderStatus status, BigDecimal total, PaymentStatus paymentStatus,
                            UUID restaurantId, UUID riderId, Instant createdAt,
                            Double deliveryLat, Double deliveryLng) { }
