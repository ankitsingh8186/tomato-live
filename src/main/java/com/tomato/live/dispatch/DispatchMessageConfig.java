package com.tomato.live.dispatch;

import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DispatchMessageConfig {

    public static final String QUEUE = "tomato.dispatch";

    @Bean(name = "dispatchRabbitQueue")
    public Queue dispatchRabbitQueue() {
        return new Queue(QUEUE, true);
    }
}