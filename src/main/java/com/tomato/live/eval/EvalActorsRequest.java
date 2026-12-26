package com.tomato.live.eval;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record EvalActorsRequest(@Min(0) int riders, @Min(0) int restaurants, @Min(0) int customers,
                                @NotNull @Valid Near near,
                                @JsonProperty("rider_capacity") @Min(1) Integer riderCapacity) {
    public record Near(@NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double lat,
                       @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double lng) { }
}
