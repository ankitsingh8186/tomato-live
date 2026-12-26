package com.tomato.live.location;

import com.tomato.live.common.ApiException;
import com.tomato.live.common.CurrentActor;
import com.tomato.live.user.Role;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/riders")
public class LocationController {
    private final LocationService locations;
    public LocationController(LocationService locations) { this.locations = locations; }

    @PostMapping("/{id}/location")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> ping(@PathVariable UUID id, @Valid @RequestBody LocationRequest request) {
        CurrentActor.requireRole(Role.RIDER);
        if (!CurrentActor.id().equals(id) && !CurrentActor.hasRole(Role.ADMIN)) throw ApiException.forbidden("Riders can only update their own location");
        locations.update(id, request.lat(), request.lng());
        return Map.of("accepted", true, "rider_id", id, "received_at", java.time.Instant.now());
    }
}
