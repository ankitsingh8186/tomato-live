package com.tomato.live.dispatch;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RiderOfferRepository extends JpaRepository<RiderOffer, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from RiderOffer o where o.id = :id")
    Optional<RiderOffer> findLockedById(@Param("id") UUID id);

    boolean existsByOrderIdAndStatus(UUID orderId, OfferStatus status);
    List<RiderOffer> findByOrderIdAndStatus(UUID orderId, OfferStatus status);
    List<RiderOffer> findByOrderId(UUID orderId);
    List<RiderOffer> findByRiderIdAndStatusAndExpiresAtAfter(UUID riderId, OfferStatus status, Instant now);
    List<RiderOffer> findTop200ByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc(OfferStatus status, Instant now);
}
