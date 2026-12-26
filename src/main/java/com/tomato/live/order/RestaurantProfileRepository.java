package com.tomato.live.order;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface RestaurantProfileRepository extends JpaRepository<RestaurantProfile, UUID> { }
