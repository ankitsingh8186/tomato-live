package com.tomato.live.dispatch;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class DispatchQueue {
    private final RabbitTemplate rabbitTemplate;
    public DispatchQueue(RabbitTemplate rabbitTemplate) { this.rabbitTemplate = rabbitTemplate; }

    public void enqueue(UUID orderId) {
        rabbitTemplate.convertAndSend(DispatchMessageConfig.QUEUE, orderId.toString());
    }
}
