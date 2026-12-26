package com.tomato.live.dispatch;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

public record OfferView(@JsonProperty("offer_id") UUID offerId,
                        @JsonProperty("order_id") UUID orderId) { }
