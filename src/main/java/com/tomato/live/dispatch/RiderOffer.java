package com.tomato.live.dispatch;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rider_offers", indexes = {
        @Index(name = "idx_offer_order_status", columnList = "order_id,status"),
        @Index(name = "idx_offer_rider_status", columnList = "rider_id,status"),
        @Index(name = "idx_offer_expiry", columnList = "status,expires_at")
})
@Getter @Setter @NoArgsConstructor
public class RiderOffer {
    @Id
    private UUID id;
    @Column(name = "order_id", nullable = false)
    private UUID orderId;
    @Column(name = "rider_id", nullable = false)
    private UUID riderId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OfferStatus status;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
    private Instant respondedAt;

    public RiderOffer(UUID orderId, UUID riderId, Instant expiresAt) {
        this.id = UUID.randomUUID();
        this.orderId = orderId;
        this.riderId = riderId;
        this.status = OfferStatus.PENDING;
        this.createdAt = Instant.now();
        this.expiresAt = expiresAt;
    }
}
