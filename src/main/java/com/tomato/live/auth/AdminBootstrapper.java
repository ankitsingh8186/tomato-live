package com.tomato.live.auth;

import com.tomato.live.user.AppUser;
import com.tomato.live.user.AppUserRepository;
import com.tomato.live.user.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class AdminBootstrapper implements CommandLineRunner {
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final String email;
    private final String password;

    public AdminBootstrapper(AppUserRepository users, PasswordEncoder encoder,
                             @Value("${app.admin.email:}") String email,
                             @Value("${app.admin.password:}") String password) {
        this.users = users; this.encoder = encoder; this.email = email; this.password = password;
    }

    @Override
    public void run(String... args) {
        if (email == null || email.isBlank() || password == null || password.length() < 12) return;
        if (users.existsByEmailIgnoreCase(email)) return;
        AppUser admin = new AppUser();
        admin.setId(UUID.randomUUID()); admin.setName("Tomato Admin"); admin.setEmail(email.trim().toLowerCase());
        admin.setPasswordHash(encoder.encode(password)); admin.setRole(Role.ADMIN);
        users.save(admin);
    }
}
