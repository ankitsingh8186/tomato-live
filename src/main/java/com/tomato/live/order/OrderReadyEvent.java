package com.tomato.live.order;

import java.util.UUID;

public record OrderReadyEvent(UUID orderId) { }
