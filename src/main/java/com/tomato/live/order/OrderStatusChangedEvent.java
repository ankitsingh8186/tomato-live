package com.tomato.live.order;

import java.util.UUID;

public record OrderStatusChangedEvent(UUID orderId, OrderStatus status) { }
