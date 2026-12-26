package com.tomato.live.order;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record RestaurantLocationRequest(@NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double lat,
                                        @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double lng) { }
