package com.pos.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "tax_groups")
public class TaxGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @Column(length = 300)
    private String description;

    @Column(length = 200)
    private String taxRateIds;

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getTaxRateIds() { return taxRateIds; }
    public void setTaxRateIds(String taxRateIds) { this.taxRateIds = taxRateIds; }
}
