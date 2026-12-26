package com.tomato.live.dispatch;

import com.tomato.live.location.LocationService;
import com.tomato.live.order.OrderEntity;
import com.tomato.live.order.OrderRepository;
import com.tomato.live.order.OrderStatus;
import com.tomato.live.order.PaymentStatus;
import com.tomato.live.order.RestaurantProfile;
import com.tomato.live.order.RestaurantProfileRepository;
import com.tomato.live.rider.Rider;
import com.tomato.live.rider.RiderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@DataJpaTest
@Testcontainers(disabledWithoutDocker = true)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(DispatchService.class)
class DispatchConcurrencyTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired OrderRepository orders;
    @Autowired RestaurantProfileRepository restaurants;
    @Autowired RiderRepository riders;
    @Autowired RiderOfferRepository offers;
    @Autowired DispatchService dispatch;
    @MockBean LocationService locations;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void parallelOrdersCannotReserveMoreThanRiderCapacity() throws Exception {
        UUID restaurantId = UUID.randomUUID();
        UUID riderId = UUID.randomUUID();
        restaurants.saveAndFlush(new RestaurantProfile(restaurantId, 30.9, 75.85));
        riders.saveAndFlush(new Rider(riderId, 1));
        UUID orderA = readyOrder(restaurantId);
        UUID orderB = readyOrder(restaurantId);
        when(locations.nearbyRiders(30.9, 75.85, 5.0)).thenReturn(List.of(riderId));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = pool.submit(() -> dispatch.dispatch(orderA));
            Future<?> second = pool.submit(() -> dispatch.dispatch(orderB));
            first.get(); second.get();
        } finally {
            pool.shutdownNow();
        }

        int pendingOffers = offers.findByOrderIdAndStatus(orderA, OfferStatus.PENDING).size()
                + offers.findByOrderIdAndStatus(orderB, OfferStatus.PENDING).size();
        Rider persistedRider = riders.findById(riderId).orElseThrow();
        assertTrue(pendingOffers <= 1, "one rider with capacity one cannot hold two pending offers");
        assertTrue(persistedRider.getActiveLoad() <= persistedRider.getCapacity());
    }

    private UUID readyOrder(UUID restaurantId) {
        OrderEntity order = new OrderEntity();
        order.setId(UUID.randomUUID()); order.setCustomerId(UUID.randomUUID()); order.setRestaurantId(restaurantId);
        order.setStatus(OrderStatus.READY); order.setPaymentStatus(PaymentStatus.SUCCEEDED);
        order.setTotal(new BigDecimal("100.00"));
        return orders.saveAndFlush(order).getId();
    }
}
