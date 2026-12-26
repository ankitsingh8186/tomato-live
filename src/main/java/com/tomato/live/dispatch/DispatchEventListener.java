package com.tomato.live.dispatch;

import com.tomato.live.order.OrderReadyEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class DispatchEventListener {
    private final DispatchQueue queue;
    public DispatchEventListener(DispatchQueue queue) { this.queue = queue; }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderReady(OrderReadyEvent event) { queue.enqueue(event.orderId()); }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRetry(DispatchRetryEvent event) { queue.enqueue(event.orderId()); }
}
