package com.tomato.live.dispatch;

import com.tomato.live.rider.RiderRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class OfferExpiryScheduler {
    private final RiderOfferRepository offers;
    private final RiderRepository riders;
    private final ApplicationEventPublisher events;

    public OfferExpiryScheduler(RiderOfferRepository offers, RiderRepository riders, ApplicationEventPublisher events) {
        this.offers = offers; this.riders = riders; this.events = events;
    }

    @Scheduled(fixedDelayString = "${app.dispatch.expiry-scan-ms:1000}")
    @Transactional
    public void expireOffers() {
        for (RiderOffer candidate : offers.findTop200ByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc(OfferStatus.PENDING, Instant.now())) {
            RiderOffer offer = offers.findLockedById(candidate.getId()).orElse(null);
            if (offer == null || offer.getStatus() != OfferStatus.PENDING || offer.getExpiresAt().isAfter(Instant.now())) continue;
            offer.setStatus(OfferStatus.EXPIRED); offer.setRespondedAt(Instant.now()); offers.save(offer);
            riders.findLockedById(offer.getRiderId()).ifPresent(rider -> {
                rider.setActiveLoad(Math.max(0, rider.getActiveLoad() - 1)); riders.save(rider);
            });
            events.publishEvent(new DispatchRetryEvent(offer.getOrderId()));
        }
    }
}
