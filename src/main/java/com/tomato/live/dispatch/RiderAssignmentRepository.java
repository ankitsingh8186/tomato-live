package com.tomato.live.dispatch;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RiderAssignmentRepository extends JpaRepository<RiderAssignment, UUID> {
    boolean existsByOrderId(UUID orderId);
    Optional<RiderAssignment> findByOrderId(UUID orderId);
    Optional<RiderAssignment> findByOrderIdAndStatus(UUID orderId, AssignmentStatus status);
    List<RiderAssignment> findByRiderIdAndStatus(UUID riderId, AssignmentStatus status);
}
