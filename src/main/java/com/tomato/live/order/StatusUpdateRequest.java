package com.tomato.live.order;

import jakarta.validation.constraints.NotNull;

public record StatusUpdateRequest(@NotNull OrderStatus status, String reason) { }
