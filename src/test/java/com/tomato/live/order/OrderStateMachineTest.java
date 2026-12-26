package com.tomato.live.order;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OrderStateMachineTest {
    @Test
    void acceptsOnlyDocumentedForwardTransitions() {
        assertTrue(OrderStatus.PLACED.canTransitionTo(OrderStatus.ACCEPTED));
        assertTrue(OrderStatus.ACCEPTED.canTransitionTo(OrderStatus.READY));
        assertTrue(OrderStatus.READY.canTransitionTo(OrderStatus.PICKED_UP));
        assertTrue(OrderStatus.PICKED_UP.canTransitionTo(OrderStatus.DELIVERED));
        assertTrue(OrderStatus.PLACED.canTransitionTo(OrderStatus.CANCELLED));
        assertFalse(OrderStatus.PLACED.canTransitionTo(OrderStatus.READY));
        assertFalse(OrderStatus.READY.canTransitionTo(OrderStatus.DELIVERED));
        assertFalse(OrderStatus.DELIVERED.canTransitionTo(OrderStatus.CANCELLED));
        assertFalse(OrderStatus.CANCELLED.canTransitionTo(OrderStatus.PLACED));
    }
}
