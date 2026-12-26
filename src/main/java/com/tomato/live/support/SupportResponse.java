package com.tomato.live.support;

import com.tomato.live.order.OrderStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SupportResponse(UUID orderId, OrderStatus orderStatus, String answer,
                              DelayReason delayReason, Long etaMinutes,
                              List<String> toolsCalled, Instant dataAsOf) { }
