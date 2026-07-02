package com.smartlogix.order.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "benefit_selections")
public class BenefitSelection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Usuario que eligió el beneficio.
    @Column(nullable = false, length = 80)
    private String customerUsername;

    // Datos guardados como respaldo del beneficio elegido.
    @Column(nullable = false)
    private Long benefitId;

    @Column(nullable = false, length = 120)
    private String benefitName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BenefitType benefitType;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal discountValue;

    @Column(nullable = false)
    private int requiredPoints;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BenefitSelectionStatus status;

    @Column(nullable = false)
    private OffsetDateTime selectedAt;

    // Estos campos se llenarán cuando se cree la venta.
    private OffsetDateTime appliedAt;

    private OffsetDateTime cancelledAt;

    @Column(length = 50)
    private String orderNumber;

    @Column(precision = 14, scale = 2)
    private BigDecimal discountAmount;

    @PrePersist
    public void beforeInsert() {
        if (selectedAt == null) {
            selectedAt = OffsetDateTime.now();
        }

        if (status == null) {
            status = BenefitSelectionStatus.SELECTED;
        }
    }

    public Long getId() {
        return id;
    }

    public String getCustomerUsername() {
        return customerUsername;
    }

    public void setCustomerUsername(String customerUsername) {
        this.customerUsername = customerUsername;
    }

    public Long getBenefitId() {
        return benefitId;
    }

    public void setBenefitId(Long benefitId) {
        this.benefitId = benefitId;
    }

    public String getBenefitName() {
        return benefitName;
    }

    public void setBenefitName(String benefitName) {
        this.benefitName = benefitName;
    }

    public BenefitType getBenefitType() {
        return benefitType;
    }

    public void setBenefitType(BenefitType benefitType) {
        this.benefitType = benefitType;
    }

    public BigDecimal getDiscountValue() {
        return discountValue;
    }

    public void setDiscountValue(BigDecimal discountValue) {
        this.discountValue = discountValue;
    }

    public int getRequiredPoints() {
        return requiredPoints;
    }

    public void setRequiredPoints(int requiredPoints) {
        this.requiredPoints = requiredPoints;
    }

    public BenefitSelectionStatus getStatus() {
        return status;
    }

    public void setStatus(BenefitSelectionStatus status) {
        this.status = status;
    }

    public OffsetDateTime getSelectedAt() {
        return selectedAt;
    }

    public void setSelectedAt(OffsetDateTime selectedAt) {
        this.selectedAt = selectedAt;
    }

    public OffsetDateTime getAppliedAt() {
        return appliedAt;
    }

    public void setAppliedAt(OffsetDateTime appliedAt) {
        this.appliedAt = appliedAt;
    }

    public OffsetDateTime getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(OffsetDateTime cancelledAt) {
        this.cancelledAt = cancelledAt;
    }

    public String getOrderNumber() {
        return orderNumber;
    }

    public void setOrderNumber(String orderNumber) {
        this.orderNumber = orderNumber;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public void setDiscountAmount(BigDecimal discountAmount) {
        this.discountAmount = discountAmount;
    }
}