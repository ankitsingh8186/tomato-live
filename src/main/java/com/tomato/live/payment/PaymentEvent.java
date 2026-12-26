package com.tomato.live.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "payment_events")
@Getter @Setter @NoArgsConstructor
public class PaymentEvent {
    @Id
    @Column(length = 180)
    private String id;
    @Column(nullable = false, length = 80)
    private String type;
    @Column(nullable = false)
    private Instant receivedAt;
    @Column(nullable = false)
    private boolean processed;

    public PaymentEvent(String id, String type) {
        this.id = id;
        this.type = type;
        this.receivedAt = Instant.now();
        this.processed = false;
    }
}
