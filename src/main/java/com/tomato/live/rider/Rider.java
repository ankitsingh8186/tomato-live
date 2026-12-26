package com.tomato.live.rider;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "riders")
@Getter @Setter @NoArgsConstructor
public class Rider {
    @Id
    private UUID id;
    @Column(nullable = false)
    private int capacity;
    @Column(nullable = false)
    private int activeLoad;
    @Column(nullable = false)
    private Instant createdAt;

    public Rider(UUID id, int capacity) {
        this.id = id;
        this.capacity = capacity;
        this.activeLoad = 0;
        this.createdAt = Instant.now();
    }
}
