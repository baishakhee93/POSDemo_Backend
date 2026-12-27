package com.pos.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "stock_transfers")
public class StockTransfer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String transferNumber;

    @Column(nullable = false)
    private Long fromStoreId;

    @Column(nullable = false)
    private Long toStoreId;

    @Column(nullable = false, length = 30)
    private String status = "REQUESTED"; // REQUESTED, APPROVED, DISPATCHED, RECEIVED, CANCELLED

    @Column(length = 500)
    private String notes;

    @OneToMany(mappedBy = "stockTransfer", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<StockTransferItem> items = new ArrayList<>();

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() { this.createdAt = Instant.now(); }

    public Long getId() { return id; }
    public String getTransferNumber() { return transferNumber; }
    public void setTransferNumber(String transferNumber) { this.transferNumber = transferNumber; }
    public Long getFromStoreId() { return fromStoreId; }
    public void setFromStoreId(Long fromStoreId) { this.fromStoreId = fromStoreId; }
    public Long getToStoreId() { return toStoreId; }
    public void setToStoreId(Long toStoreId) { this.toStoreId = toStoreId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public List<StockTransferItem> getItems() { return items; }
    public Instant getCreatedAt() { return createdAt; }
}
