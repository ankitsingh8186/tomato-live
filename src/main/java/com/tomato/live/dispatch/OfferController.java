package com.tomato.live.dispatch;

import com.tomato.live.common.CurrentActor;
import com.tomato.live.user.Role;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/riders")
public class OfferController {
    private final OfferService offers;
    public OfferController(OfferService offers) { this.offers = offers; }

    @GetMapping("/{id}/offers")
    public Map<String, List<OfferView>> list(@PathVariable UUID id) {
        CurrentActor.requireRole(Role.RIDER);
        return Map.of("offers", offers.list(id));
    }

    @PostMapping("/{id}/offers/{offerId}/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void accept(@PathVariable UUID id, @PathVariable UUID offerId) {
        CurrentActor.requireRole(Role.RIDER);
        offers.accept(id, offerId);
    }
}
