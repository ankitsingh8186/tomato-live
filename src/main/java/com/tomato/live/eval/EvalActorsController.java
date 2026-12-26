package com.tomato.live.eval;

import com.tomato.live.auth.TokenService;
import com.tomato.live.common.ApiException;
import com.tomato.live.location.LocationService;
import com.tomato.live.order.CustomerProfile;
import com.tomato.live.order.CustomerProfileRepository;
import com.tomato.live.order.RestaurantProfile;
import com.tomato.live.order.RestaurantProfileRepository;
import com.tomato.live.rider.Rider;
import com.tomato.live.rider.RiderRepository;
import com.tomato.live.user.AppUser;
import com.tomato.live.user.AppUserRepository;
import com.tomato.live.user.Role;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/eval")
public class EvalActorsController {
    private final AppUserRepository users;
    private final RiderRepository riders;
    private final RestaurantProfileRepository restaurants;
    private final CustomerProfileRepository customers;
    private final TokenService tokens;
    private final LocationService locations;
    private final boolean enabled;

    public EvalActorsController(AppUserRepository users, RiderRepository riders, RestaurantProfileRepository restaurants,
                                TokenService tokens, LocationService locations, CustomerProfileRepository customers,
                                @Value("${app.eval.enabled:false}") boolean enabled) {
        this.users = users; this.riders = riders; this.restaurants = restaurants; this.tokens = tokens;
        this.locations = locations; this.customers = customers; this.enabled = enabled;
    }

    @PostMapping("/actors")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public EvalActorsResponse createActors(@Valid @RequestBody EvalActorsRequest request) {
        if (!enabled) throw ApiException.notFound("Evaluation actor creation is disabled");
        if ((long) request.riders() + request.restaurants() + request.customers() > 1000)
            throw ApiException.badRequest("At most 1000 evaluation actors may be created per request");
        List<EvalActorsResponse.RiderActor> riderActors = new ArrayList<>();
        List<EvalActorsResponse.SimpleActor> restaurantActors = new ArrayList<>();
        List<EvalActorsResponse.SimpleActor> customerActors = new ArrayList<>();
        int capacity = request.riderCapacity() == null ? 2 : request.riderCapacity();

        for (int i = 0; i < request.riders(); i++) {
            UUID id = UUID.randomUUID();
            AppUser user = actor(id, "Eval Rider " + i, "rider", i, Role.RIDER);
            users.save(user); riders.save(new Rider(id, capacity));
            double lat = request.near().lat() + (i % 10) * 0.00015;
            double lng = request.near().lng() + (i / 10) * 0.00015;
            locations.update(id, lat, lng);
            riderActors.add(new EvalActorsResponse.RiderActor(id, tokens.issue(id, Role.RIDER), capacity));
        }
        for (int i = 0; i < request.restaurants(); i++) {
            UUID id = UUID.randomUUID();
            users.save(actor(id, "Eval Restaurant " + i, "restaurant", i, Role.RESTAURANT));
            restaurants.save(new RestaurantProfile(id, request.near().lat(), request.near().lng()));
            restaurantActors.add(new EvalActorsResponse.SimpleActor(id, tokens.issue(id, Role.RESTAURANT)));
        }
        for (int i = 0; i < request.customers(); i++) {
            UUID id = UUID.randomUUID();
            users.save(actor(id, "Eval Customer " + i, "customer", i, Role.CUSTOMER));
            double lat = request.near().lat() + (i % 20) * 0.0001;
            double lng = request.near().lng() + (i / 20) * 0.0001;
            customers.save(new CustomerProfile(id, lat, lng));
            customerActors.add(new EvalActorsResponse.SimpleActor(id, tokens.issue(id, Role.CUSTOMER)));
        }
        return new EvalActorsResponse(riderActors, restaurantActors, customerActors);
    }

    private AppUser actor(UUID id, String name, String prefix, int index, Role role) {
        AppUser user = new AppUser();
        user.setId(id); user.setName(name); user.setEmail(prefix + "-" + id + "@eval.tomato.local");
        user.setPasswordHash("!eval-token-only!"); user.setRole(role);
        return user;
    }
}
