package com.smartlogix.order.repository;

import com.smartlogix.order.domain.PointsTransaction;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PointsTransactionRepository extends JpaRepository<PointsTransaction, Long> {

    List<PointsTransaction> findByUsernameOrderByCreatedAtDesc(String username);
}