package com.tomato.live.order;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateOrderRequest(@JsonAlias("restaurant_id") @NotNull UUID restaurantId,
                                 @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal total,
                                 @JsonAlias("delivery_lat") @DecimalMin("-90.0") @DecimalMax("90.0") Double deliveryLat,
                                 @JsonAlias("delivery_lng") @DecimalMin("-180.0") @DecimalMax("180.0") Double deliveryLng) { }
