package com.tomato.live.dispatch;

import java.util.UUID;

public record DispatchRetryEvent(UUID orderId) { }
