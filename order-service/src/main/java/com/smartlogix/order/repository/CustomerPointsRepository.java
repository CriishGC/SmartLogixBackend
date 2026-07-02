package com.smartlogix.order.repository;

import com.smartlogix.order.domain.CustomerPoints;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerPointsRepository extends JpaRepository<CustomerPoints, Long> {

    Optional<CustomerPoints> findByUsername(String username);
}