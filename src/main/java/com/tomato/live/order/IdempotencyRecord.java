package com.tomato.live.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "idempotency_keys")
@Getter @Setter @NoArgsConstructor
public class IdempotencyRecord {
    @Id
    @Column(name = "idempotency_key", length = 180)
    private String key;
    @Column(nullable = false, length = 64)
    private String requestHash;
    @Column(nullable = false)
    private UUID orderId;
}
