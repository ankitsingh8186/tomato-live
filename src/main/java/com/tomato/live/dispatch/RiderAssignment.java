package com.tomato.live.dispatch;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rider_assignments", uniqueConstraints = @UniqueConstraint(name = "uk_assignment_order", columnNames = "order_id"),
        indexes = @Index(name = "idx_assignment_rider_status", columnList = "rider_id,status"))
@Getter @Setter @NoArgsConstructor
public class RiderAssignment {
    @Id
    private UUID id;
    @Column(name = "order_id", nullable = false)
    private UUID orderId;
    @Column(name = "rider_id", nullable = false)
    private UUID riderId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AssignmentStatus status;
    @Column(nullable = false)
    private Instant assignedAt;
    private Instant completedAt;

    public RiderAssignment(UUID orderId, UUID riderId) {
        this.id = UUID.randomUUID();
        this.orderId = orderId;
        this.riderId = riderId;
        this.status = AssignmentStatus.ACTIVE;
        this.assignedAt = Instant.now();
    }
}
