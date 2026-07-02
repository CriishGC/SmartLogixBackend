package com.smartlogix.order.repository;

import com.smartlogix.order.domain.Benefit;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BenefitRepository extends JpaRepository<Benefit, Long> {

    List<Benefit> findByActiveTrue();

    Optional<Benefit> findByIdAndActiveTrue(Long id);
}