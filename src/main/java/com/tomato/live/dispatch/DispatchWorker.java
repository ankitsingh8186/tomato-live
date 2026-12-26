package com.tomato.live.dispatch;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class DispatchWorker {
    private final DispatchService dispatchService;
    public DispatchWorker(DispatchService dispatchService) { this.dispatchService = dispatchService; }

    @RabbitListener(queues = DispatchMessageConfig.QUEUE)
    public void process(String orderId) { dispatchService.dispatch(UUID.fromString(orderId)); }
}
