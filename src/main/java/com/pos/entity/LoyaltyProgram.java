package com.pos.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "loyalty_programs")
public class LoyaltyProgram {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal spendPerPoint = new BigDecimal("10.00");

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal pointRedeemValue = new BigDecimal("1.00");

    @Column(nullable = false)
    private boolean active = true;

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public BigDecimal getSpendPerPoint() { return spendPerPoint; }
    public void setSpendPerPoint(BigDecimal spendPerPoint) { this.spendPerPoint = spendPerPoint; }
    public BigDecimal getPointRedeemValue() { return pointRedeemValue; }
    public void setPointRedeemValue(BigDecimal pointRedeemValue) { this.pointRedeemValue = pointRedeemValue; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
