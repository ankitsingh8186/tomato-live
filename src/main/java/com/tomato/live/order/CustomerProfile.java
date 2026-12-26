package com.tomato.live.order;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "customer_profiles")
@Getter @Setter @NoArgsConstructor
public class CustomerProfile {
    @Id
    private UUID id;
    private Double lat;
    private Double lng;

    public CustomerProfile(UUID id, Double lat, Double lng) {
        this.id = id; this.lat = lat; this.lng = lng;
    }
}
