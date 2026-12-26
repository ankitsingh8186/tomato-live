package com.tomato.live.auth;

import com.tomato.live.common.ApiException;
import com.tomato.live.order.CustomerProfile;
import com.tomato.live.order.CustomerProfileRepository;
import com.tomato.live.order.RestaurantProfile;
import com.tomato.live.order.RestaurantProfileRepository;
import com.tomato.live.rider.Rider;
import com.tomato.live.rider.RiderRepository;
import com.tomato.live.user.AppUser;
import com.tomato.live.user.AppUserRepository;
import com.tomato.live.user.Role;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AuthService {
    private final AppUserRepository users;
    private final RiderRepository riders;
    private final RestaurantProfileRepository restaurants;
    private final CustomerProfileRepository customers;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokens;

    public AuthService(AppUserRepository users, RiderRepository riders, RestaurantProfileRepository restaurants,
                       PasswordEncoder passwordEncoder, TokenService tokens, CustomerProfileRepository customers) {
        this.users = users; this.riders = riders; this.restaurants = restaurants; this.customers = customers;
        this.passwordEncoder = passwordEncoder; this.tokens = tokens;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        Role role;
        try { role = Role.valueOf(request.role().trim().toUpperCase()); }
        catch (Exception ex) { throw ApiException.badRequest("Role must be CUSTOMER, RESTAURANT or RIDER"); }
        if (role == Role.ADMIN) throw ApiException.forbidden("Admin accounts cannot be self-registered");
        if (users.existsByEmailIgnoreCase(request.email())) throw ApiException.conflict("Email is already registered");
        UUID id = UUID.randomUUID();
        AppUser user = new AppUser();
        user.setId(id); user.setName(request.name().trim()); user.setEmail(request.email().trim().toLowerCase());
        user.setPasswordHash(passwordEncoder.encode(request.password())); user.setRole(role);
        users.save(user);
        if (role == Role.RIDER) riders.save(new Rider(id, request.capacity() == null ? 2 : request.capacity()));
        if (role == Role.RESTAURANT) restaurants.save(new RestaurantProfile(id, request.lat(), request.lng()));
        if (role == Role.CUSTOMER) customers.save(new CustomerProfile(id, request.lat(), request.lng()));
        return new AuthResponse(id, role, tokens.issue(id, role));
    }

    public AuthResponse login(LoginRequest request) {
        AppUser user = users.findByEmailIgnoreCase(request.email())
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password"));
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) throw ApiException.unauthorized("Invalid email or password");
        return new AuthResponse(user.getId(), user.getRole(), tokens.issue(user.getId(), user.getRole()));
    }
}
