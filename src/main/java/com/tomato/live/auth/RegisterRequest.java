package com.tomato.live.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(@NotBlank @Size(max = 120) String name, @Email @NotBlank String email,
                              @NotBlank @Size(min = 8, max = 100) String password, @NotBlank String role,
                              @Min(1) Integer capacity, @DecimalMin("-90.0") @DecimalMax("90.0") Double lat,
                              @DecimalMin("-180.0") @DecimalMax("180.0") Double lng) { }
