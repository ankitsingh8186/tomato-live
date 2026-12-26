package com.tomato.live.tracking;

import com.tomato.live.order.OrderRepository;
import com.tomato.live.order.OrderService;
import com.tomato.live.order.OrderStatusChangedEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class OrderTrackingEventListener {
    private final OrderRepository orders;
    private final OrderService orderService;
    private final TrackingService tracking;

    public OrderTrackingEventListener(OrderRepository orders, OrderService orderService, TrackingService tracking) {
        this.orders = orders; this.orderService = orderService; this.tracking = tracking;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onStatusChanged(OrderStatusChangedEvent event) {
        orders.findById(event.orderId()).ifPresent(order -> tracking.publish(order.getId(), "order_status", orderService.response(order)));
    }
}
