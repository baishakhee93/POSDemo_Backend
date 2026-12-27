package com.pos.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "product_barcodes")
public class ProductBarcode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(nullable = false, unique = true, length = 64)
    private String barcode;

    @Column(length = 30)
    private String format = "EAN13";

    @Column(nullable = false)
    private boolean primaryBarcode = false;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() { this.createdAt = Instant.now(); }

    public Long getId() { return id; }
    public Product getProduct() { return product; }
    public void setProduct(Product product) { this.product = product; }
    public String getBarcode() { return barcode; }
    public void setBarcode(String barcode) { this.barcode = barcode; }
    public String getFormat() { return format; }
    public void setFormat(String format) { this.format = format; }
    public boolean isPrimaryBarcode() { return primaryBarcode; }
    public void setPrimaryBarcode(boolean primaryBarcode) { this.primaryBarcode = primaryBarcode; }
    public Instant getCreatedAt() { return createdAt; }
}
