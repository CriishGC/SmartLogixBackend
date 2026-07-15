package com.smartlogix.order.service;

import com.smartlogix.order.domain.Benefit;
import com.smartlogix.order.domain.BenefitSelection;
import com.smartlogix.order.domain.BenefitSelectionStatus;
import com.smartlogix.order.domain.BenefitType;
import com.smartlogix.order.domain.CustomerPoints;
import com.smartlogix.order.domain.PointsTransaction;
import com.smartlogix.order.domain.PurchaseOrder;
import com.smartlogix.order.dto.BenefitResponse;
import com.smartlogix.order.dto.BenefitSelectionResponse;
import com.smartlogix.order.dto.PointsSummaryResponse;
import com.smartlogix.order.dto.PointsTransactionResponse;
import com.smartlogix.order.repository.BenefitRepository;
import com.smartlogix.order.repository.BenefitSelectionRepository;
import com.smartlogix.order.repository.CustomerPointsRepository;
import com.smartlogix.order.repository.PointsTransactionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PointsService {

    private final CustomerPointsRepository customerPointsRepository;
    private final PointsTransactionRepository transactionRepository;
    private final BenefitRepository benefitRepository;
    private final BenefitSelectionRepository selectionRepository;

    public PointsService(
            CustomerPointsRepository customerPointsRepository,
            PointsTransactionRepository transactionRepository,
            BenefitRepository benefitRepository,
            BenefitSelectionRepository selectionRepository
    ) {
        this.customerPointsRepository = customerPointsRepository;
        this.transactionRepository = transactionRepository;
        this.benefitRepository = benefitRepository;
        this.selectionRepository = selectionRepository;
    }

    public CustomerPoints getOrCreateAccount(String rawUsername) {
        String username = normalizeUsername(rawUsername);

        return customerPointsRepository.findByUsername(username)
                .orElseGet(() -> {
                    CustomerPoints account = new CustomerPoints();
                    account.setUsername(username);
                    account.setPointsBalance(0);

                    return customerPointsRepository.save(account);
                });
    }

    public int calculatePoints(BigDecimal totalAmount) {
        if (totalAmount == null || totalAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }

        return totalAmount
                .divide(BigDecimal.valueOf(1000), 0, RoundingMode.DOWN)
                .intValue();
    }

    public int addPointsForOrder(
            String rawUsername,
            String orderNumber,
            BigDecimal totalAmount
    ) {
        String username = normalizeUsername(rawUsername);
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
        transaction.setDescription(
                "Puntos acumulados por compra " + orderNumber
        );

        transactionRepository.save(transaction);

        return points;
    }

    @Transactional(readOnly = true)
    public PointsSummaryResponse getSummary(String rawUsername) {
        String username = normalizeUsername(rawUsername);

        int pointsBalance = customerPointsRepository.findByUsername(username)
                .map(CustomerPoints::getPointsBalance)
                .orElse(0);

        List<PointsTransactionResponse> transactions = transactionRepository
                .findByUsernameOrderByCreatedAtDesc(username)
                .stream()
                .map(this::toTransactionResponse)
                .toList();

        return new PointsSummaryResponse(
                username,
                pointsBalance,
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

    /*
     * Mantiene funcionando temporalmente el endpoint antiguo:
     * POST /redeem/{benefitId}
     *
     * Ya no descuenta puntos. Solo deja el beneficio seleccionado.
     */
    public PointsSummaryResponse redeemBenefit(
            String rawUsername,
            Long benefitId
    ) {
        selectBenefit(rawUsername, benefitId);
        return getSummary(rawUsername);
    }

    /*
     * El cliente selecciona un beneficio para su próxima venta.
     * Aquí todavía NO se descuentan puntos.
     */
    public BenefitSelectionResponse selectBenefit(
            String rawUsername,
            Long benefitId
    ) {
        String username = normalizeUsername(rawUsername);

        CustomerPoints account = getOrCreateAccount(username);

        Benefit benefit = benefitRepository.findByIdAndActiveTrue(benefitId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Beneficio no disponible"
                ));

        if (account.getPointsBalance() < benefit.getRequiredPoints()) {
            throw new IllegalArgumentException(
                    "No tienes puntos suficientes para seleccionar este beneficio"
            );
        }

        BenefitSelection currentSelection = selectionRepository
                .findFirstByCustomerUsernameAndStatusOrderBySelectedAtDesc(
                        username,
                        BenefitSelectionStatus.SELECTED
                )
                .orElse(null);

        /*
         * Si selecciona el mismo beneficio, no se duplica.
         */
        if (currentSelection != null
                && currentSelection.getBenefitId().equals(benefit.getId())) {

            return toSelectionResponse(currentSelection);
        }

        /*
         * Si tenía otro beneficio pendiente, se cancela.
         * No se devuelven puntos porque aún no se cobraron.
         */
        if (currentSelection != null) {
            cancelSelection(currentSelection);
        }

        BenefitSelection selection = new BenefitSelection();

        selection.setCustomerUsername(username);
        selection.setBenefitId(benefit.getId());
        selection.setBenefitName(benefit.getName());
        selection.setBenefitType(benefit.getType());
        selection.setDiscountValue(benefit.getDiscountValue());
        selection.setRequiredPoints(benefit.getRequiredPoints());
        selection.setStatus(BenefitSelectionStatus.SELECTED);

        return toSelectionResponse(selectionRepository.save(selection));
    }

    @Transactional(readOnly = true)
    public BenefitSelectionResponse getSelectedBenefit(String rawUsername) {
        String username = normalizeUsername(rawUsername);

        return selectionRepository
                .findFirstByCustomerUsernameAndStatusOrderBySelectedAtDesc(
                        username,
                        BenefitSelectionStatus.SELECTED
                )
                .map(this::toSelectionResponse)
                .orElse(null);
    }

    public void cancelSelectedBenefit(String rawUsername) {
        String username = normalizeUsername(rawUsername);

        BenefitSelection selection = selectionRepository
                .findFirstByCustomerUsernameAndStatusOrderBySelectedAtDesc(
                        username,
                        BenefitSelectionStatus.SELECTED
                )
                .orElseThrow(() -> new IllegalArgumentException(
                        "No tienes un beneficio seleccionado para cancelar"
                ));

        cancelSelection(selection);
    }

    /*
     * Este método se llamará desde OrderService al crear una venta.
     *
     * Si el usuario tiene un beneficio SELECTED y aún posee los puntos:
     * - calcula el descuento;
     * - actualiza el pedido;
     * - descuenta puntos;
     * - registra REDEEM;
     * - deja el beneficio en APPLIED.
     *
     * Retorna true si se aplicó un beneficio.
     */
    public boolean applySelectedBenefitToOrder(
            String rawUsername,
            PurchaseOrder order
    ) {
        String username = normalizeUsername(rawUsername);

        BenefitSelection selection = selectionRepository
                .findFirstByCustomerUsernameAndStatusOrderBySelectedAtDesc(
                        username,
                        BenefitSelectionStatus.SELECTED
                )
                .orElse(null);

        /*
         * El cliente no seleccionó nada:
         * la venta sigue normal, sin descuento.
         */
        if (selection == null) {
            return false;
        }

        CustomerPoints account = getOrCreateAccount(username);

        /*
         * Seguridad extra: se revisa nuevamente el saldo justo
         * antes de aplicar la venta.
         */
        if (account.getPointsBalance() < selection.getRequiredPoints()) {
            return false;
        }

        BigDecimal subtotal = safeAmount(order.getSubtotalAmount());
        BigDecimal shippingCost = safeAmount(order.getShippingCost());

        BigDecimal discount = calculateDiscount(
                selection,
                subtotal,
                shippingCost
        );

        /*
         * Si no existe un monto real para descontar, no se cobran puntos.
         * Ejemplo: beneficio envío gratis, pero costo de envío es $0.
         */
        if (discount.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }

        BigDecimal totalFinal = subtotal
                .add(shippingCost)
                .subtract(discount);

        if (totalFinal.compareTo(BigDecimal.ZERO) < 0) {
            totalFinal = BigDecimal.ZERO;
        }

        /*
         * Actualiza la venta.
         */
        order.setDiscountAmount(discount);
        order.setTotalAmount(totalFinal);
        order.setAppliedBenefitId(selection.getBenefitId());
        order.setAppliedBenefitName(selection.getBenefitName());
        order.setPointsRedeemed(selection.getRequiredPoints());

        /*
         * Descuenta puntos del usuario.
         */
        account.setPointsBalance(
                account.getPointsBalance() - selection.getRequiredPoints()
        );

        customerPointsRepository.save(account);

        /*
         * Deja el beneficio asociado a esta orden.
         */
        selection.setStatus(BenefitSelectionStatus.APPLIED);
        selection.setAppliedAt(OffsetDateTime.now());
        selection.setOrderNumber(order.getOrderNumber());
        selection.setDiscountAmount(discount);

        selectionRepository.save(selection);

        /*
         * Registra el movimiento de puntos.
         */
        PointsTransaction transaction = new PointsTransaction();
        transaction.setUsername(username);
        transaction.setOrderNumber(order.getOrderNumber());
        transaction.setPoints(selection.getRequiredPoints());
        transaction.setType("REDEEM");
        transaction.setDescription(
                "Beneficio aplicado: "
                        + selection.getBenefitName()
                        + " en orden "
                        + order.getOrderNumber()
        );

        transactionRepository.save(transaction);

        return true;
    }

    private BigDecimal calculateDiscount(
            BenefitSelection selection,
            BigDecimal subtotal,
            BigDecimal shippingCost
    ) {
        if (selection.getBenefitType() == BenefitType.PERCENTAGE_ORDER) {
            BigDecimal discount = subtotal
                    .multiply(selection.getDiscountValue())
                    .divide(
                            BigDecimal.valueOf(100),
                            2,
                            RoundingMode.HALF_UP
                    );

            return discount.min(subtotal);
        }

        if (selection.getBenefitType() == BenefitType.FREE_SHIPPING) {
            BigDecimal discount = shippingCost
                    .multiply(selection.getDiscountValue())
                    .divide(
                            BigDecimal.valueOf(100),
                            2,
                            RoundingMode.HALF_UP
                    );

            return discount.min(shippingCost);
        }

        return BigDecimal.ZERO;
    }

    private void cancelSelection(BenefitSelection selection) {
        selection.setStatus(BenefitSelectionStatus.CANCELLED);
        selection.setCancelledAt(OffsetDateTime.now());

        selectionRepository.save(selection);
    }

    private String normalizeUsername(String rawUsername) {
        if (rawUsername == null || rawUsername.isBlank()) {
            throw new IllegalArgumentException("El usuario es obligatorio");
        }

        return rawUsername.trim().toLowerCase();
    }

    private BigDecimal safeAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }

        return amount;
    }

    private PointsTransactionResponse toTransactionResponse(
            PointsTransaction transaction
    ) {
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
                benefit.getType(),
                benefit.getDiscountValue(),
                benefit.isActive()
        );
    }

    private BenefitSelectionResponse toSelectionResponse(
            BenefitSelection selection
    ) {
        return new BenefitSelectionResponse(
                selection.getId(),
                selection.getBenefitId(),
                selection.getBenefitName(),
                selection.getBenefitType(),
                selection.getDiscountValue(),
                selection.getRequiredPoints(),
                selection.getStatus(),
                selection.getSelectedAt(),
                selection.getOrderNumber(),
                selection.getDiscountAmount()
        );
    }
}