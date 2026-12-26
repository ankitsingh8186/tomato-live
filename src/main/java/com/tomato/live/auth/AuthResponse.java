package com.tomato.live.auth;

import com.tomato.live.user.Role;
import java.util.UUID;

public record AuthResponse(UUID userId, Role role, String token) { }
