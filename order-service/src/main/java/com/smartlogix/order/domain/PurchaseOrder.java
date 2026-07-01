package com.smartlogix.order.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class PurchaseOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String orderNumber;

    @Column(nullable = false, length = 120)
    private String customerName;

    @Column(nullable = false, length = 120)
    private String customerEmail;

    @Column(nullable = false, length = 255)
    private String shippingAddress;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrderStatus status;

    /*
     * Total final que paga el cliente:
     * subtotal + costo de envío - descuento.
     */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    /*
     * Total de productos antes de aplicar descuentos.
     */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotalAmount = BigDecimal.ZERO;

    /*
     * Valor normal del envío.
     * Más adelante se usará para aplicar el beneficio "Envío gratis".
     */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal shippingCost = BigDecimal.ZERO;

    /*
     * Monto total descontado por el beneficio seleccionado.
     */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    /*
     * Datos del beneficio aplicado automáticamente en esta venta.
     */
    @Column
    private Long appliedBenefitId;

    @Column(length = 120)
    private String appliedBenefitName;

    /*
     * Puntos descontados al usar el beneficio.
     */
    @Column(nullable = false)
    private int pointsRedeemed = 0;

    @Column(length = 40)
    private String trackingCode;

    @Column(length = 250)
    private String rejectionReason;

    @Column(nullable = false)
    private OffsetDateTime createdAt;

    /*
     * Usuario registrado al que el administrador asigna la venta.
     */
    @Column(nullable = false, length = 80)
    private String customerUsername;

    /*
     * Puntos ganados por esta venta, calculados sobre totalAmount final.
     */
    @Column(nullable = false)
    private int pointsEarned = 0;

    @OneToMany(
            mappedBy = "order",
            cascade = CascadeType.ALL,
            orphanRemoval = true,
            fetch = FetchType.EAGER
    )
    private List<OrderLine> lines = new ArrayList<>();

    @PrePersist
    public void beforeInsert() {
        this.createdAt = OffsetDateTime.now();

        if (this.orderNumber == null || this.orderNumber.isBlank()) {
            this.orderNumber = "ORD-"
                    + UUID.randomUUID().toString()
                            .substring(0, 8)
                            .toUpperCase();
        }
    }

    public Long getId() {
        return id;
    }

    public String getOrderNumber() {
        return orderNumber;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public void setCustomerEmail(String customerEmail) {
        this.customerEmail = customerEmail;
    }

    public String getShippingAddress() {
        return shippingAddress;
    }

    public void setShippingAddress(String shippingAddress) {
        this.shippingAddress = shippingAddress;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public void setStatus(OrderStatus status) {
        this.status = status;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
    }

    public BigDecimal getSubtotalAmount() {
        return subtotalAmount;
    }

    public void setSubtotalAmount(BigDecimal subtotalAmount) {
        this.subtotalAmount = subtotalAmount;
    }

    public BigDecimal getShippingCost() {
        return shippingCost;
    }

    public void setShippingCost(BigDecimal shippingCost) {
        this.shippingCost = shippingCost;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public void setDiscountAmount(BigDecimal discountAmount) {
        this.discountAmount = discountAmount;
    }

    public Long getAppliedBenefitId() {
        return appliedBenefitId;
    }

    public void setAppliedBenefitId(Long appliedBenefitId) {
        this.appliedBenefitId = appliedBenefitId;
    }

    public String getAppliedBenefitName() {
        return appliedBenefitName;
    }

    public void setAppliedBenefitName(String appliedBenefitName) {
        this.appliedBenefitName = appliedBenefitName;
    }

    public int getPointsRedeemed() {
        return pointsRedeemed;
    }

    public void setPointsRedeemed(int pointsRedeemed) {
        this.pointsRedeemed = pointsRedeemed;
    }

    public String getTrackingCode() {
        return trackingCode;
    }

    public void setTrackingCode(String trackingCode) {
        this.trackingCode = trackingCode;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public void setRejectionReason(String rejectionReason) {
        this.rejectionReason = rejectionReason;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public String getCustomerUsername() {
        return customerUsername;
    }

    public void setCustomerUsername(String customerUsername) {
        this.customerUsername = customerUsername;
    }

    public int getPointsEarned() {
        return pointsEarned;
    }

    public void setPointsEarned(int pointsEarned) {
        this.pointsEarned = pointsEarned;
    }

    public List<OrderLine> getLines() {
        return lines;
    }

    public void addLine(OrderLine line) {
        line.setOrder(this);
        this.lines.add(line);
    }
}