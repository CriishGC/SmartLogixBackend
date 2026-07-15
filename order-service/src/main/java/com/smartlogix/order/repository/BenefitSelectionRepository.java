package com.smartlogix.order.repository;

import com.smartlogix.order.domain.BenefitSelection;
import com.smartlogix.order.domain.BenefitSelectionStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BenefitSelectionRepository
        extends JpaRepository<BenefitSelection, Long> {

    Optional<BenefitSelection> findFirstByCustomerUsernameAndStatusOrderBySelectedAtDesc(
            String customerUsername,
            BenefitSelectionStatus status
    );
}