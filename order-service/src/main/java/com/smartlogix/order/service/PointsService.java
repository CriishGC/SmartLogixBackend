package com.smartlogix.order.service;

import com.smartlogix.order.domain.Benefit;
import com.smartlogix.order.domain.CustomerPoints;
import com.smartlogix.order.domain.PointsTransaction;
import com.smartlogix.order.dto.BenefitResponse;
import com.smartlogix.order.dto.PointsSummaryResponse;
import com.smartlogix.order.dto.PointsTransactionResponse;
import com.smartlogix.order.repository.BenefitRepository;
import com.smartlogix.order.repository.CustomerPointsRepository;
import com.smartlogix.order.repository.PointsTransactionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PointsService {

    private final CustomerPointsRepository customerPointsRepository;
    private final PointsTransactionRepository transactionRepository;
    private final BenefitRepository benefitRepository;

    public PointsService(
            CustomerPointsRepository customerPointsRepository,
            PointsTransactionRepository transactionRepository,
            BenefitRepository benefitRepository
    ) {
        this.customerPointsRepository = customerPointsRepository;
        this.transactionRepository = transactionRepository;
        this.benefitRepository = benefitRepository;
    }

    public CustomerPoints getOrCreateAccount(String username) {
        return customerPointsRepository.findByUsername(username)
                .orElseGet(() -> {
                    CustomerPoints account = new CustomerPoints();
                    account.setUsername(username);
                    account.setPointsBalance(0);
                    return customerPointsRepository.save(account);
                });
    }

    public int calculatePoints(BigDecimal totalAmount) {
        if (totalAmount == null) {
            return 0;
        }

        return totalAmount
                .divide(BigDecimal.valueOf(1000), 0, RoundingMode.DOWN)
                .intValue();
    }

    public int addPointsForOrder(String username, String orderNumber, BigDecimal totalAmount) {
        int points = calculatePoints(totalAmount);

        if (points <= 0) {
            return 0;
        }

        CustomerPoints account = getOrCreateAccount(username);
        account.setPointsBalance(account.getPointsBalance() + points);
        customerPointsRepository.save(account);

        PointsTransaction transaction = new PointsTransaction();
        transaction.setUsername(username);
        transaction.setOrderNumber(orderNumber);
        transaction.setPoints(points);
        transaction.setType("EARN");
        transaction.setDescription("Puntos acumulados por compra " + orderNumber);
        transactionRepository.save(transaction);

        return points;
    }

    @Transactional(readOnly = true)
    public PointsSummaryResponse getSummary(String username) {
        CustomerPoints account = getOrCreateAccount(username);

        List<PointsTransactionResponse> transactions = transactionRepository
                .findByUsernameOrderByCreatedAtDesc(username)
                .stream()
                .map(this::toTransactionResponse)
                .toList();

        return new PointsSummaryResponse(
                username,
                account.getPointsBalance(),
                transactions
        );
    }

    @Transactional(readOnly = true)
    public List<BenefitResponse> getBenefits() {
        return benefitRepository.findByActiveTrue()
                .stream()
                .map(this::toBenefitResponse)
                .toList();
    }

    public PointsSummaryResponse redeemBenefit(String username, Long benefitId) {
        CustomerPoints account = getOrCreateAccount(username);

        Benefit benefit = benefitRepository.findByIdAndActiveTrue(benefitId)
                .orElseThrow(() -> new IllegalArgumentException("Beneficio no disponible"));

        if (account.getPointsBalance() < benefit.getRequiredPoints()) {
            throw new IllegalArgumentException("No tienes puntos suficientes para canjear este beneficio");
        }

        account.setPointsBalance(account.getPointsBalance() - benefit.getRequiredPoints());
        customerPointsRepository.save(account);

        PointsTransaction transaction = new PointsTransaction();
        transaction.setUsername(username);
        transaction.setOrderNumber(null);
        transaction.setPoints(benefit.getRequiredPoints());
        transaction.setType("REDEEM");
        transaction.setDescription("Canje de beneficio: " + benefit.getName());
        transactionRepository.save(transaction);

        return getSummary(username);
    }

    private PointsTransactionResponse toTransactionResponse(PointsTransaction transaction) {
        return new PointsTransactionResponse(
                transaction.getType(),
                transaction.getPoints(),
                transaction.getDescription(),
                transaction.getOrderNumber(),
                transaction.getCreatedAt()
        );
    }

    private BenefitResponse toBenefitResponse(Benefit benefit) {
        return new BenefitResponse(
                benefit.getId(),
                benefit.getName(),
                benefit.getDescription(),
                benefit.getRequiredPoints(),
                benefit.isActive()
        );
    }

    public java.math.BigDecimal applyBenefit(String username, Long benefitId, java.math.BigDecimal currentTotal) {
        // Lógica para aplicar el beneficio. 

        java.math.BigDecimal discount = new java.math.BigDecimal("0.10");
        java.math.BigDecimal discountAmount = currentTotal.multiply(discount);
        return currentTotal.subtract(discountAmount);
    }
}