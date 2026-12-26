package com.tomato.live.dispatch;

import com.tomato.live.order.OrderEntity;
import com.tomato.live.order.OrderRepository;
import com.tomato.live.order.OrderStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class DispatchRecoveryScheduler {
    private final OrderRepository orders;
    private final RiderAssignmentRepository assignments;
    private final RiderOfferRepository offers;
    private final DispatchQueue queue;

    public DispatchRecoveryScheduler(OrderRepository orders, RiderAssignmentRepository assignments,
                                     RiderOfferRepository offers, DispatchQueue queue) {
        this.orders = orders; this.assignments = assignments; this.offers = offers; this.queue = queue;
    }

    @Scheduled(fixedDelayString = "${app.dispatch.recovery-scan-ms:5000}")
    public void recoverReadyOrders() {
        for (OrderEntity order : orders.findTop500ByStatusOrderByCreatedAtAsc(OrderStatus.READY)) {
            if (!assignments.existsByOrderId(order.getId()) && !offers.existsByOrderIdAndStatus(order.getId(), OfferStatus.PENDING)) {
                queue.enqueue(order.getId());
            }
        }
    }
}
