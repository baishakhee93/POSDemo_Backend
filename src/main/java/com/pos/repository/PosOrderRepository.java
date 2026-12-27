package com.pos.repository;

import com.pos.entity.OrderStatus;
import com.pos.entity.PosOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PosOrderRepository extends JpaRepository<PosOrder, Long> {

    Optional<PosOrder> findByOrderNumber(String orderNumber);

    Optional<PosOrder> findByClientOrderId(String clientOrderId);

    List<PosOrder> findAllByCustomerIdOrderByCreatedAtDesc(Long customerId);

    @Query("""
        SELECT o FROM PosOrder o
        WHERE (:status IS NULL OR o.status = :status)
          AND (:from IS NULL OR o.createdAt >= :from)
          AND (:to IS NULL OR o.createdAt < :to)
        """)
    Page<PosOrder> findFiltered(
            @Param("status") OrderStatus status,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);

    @Query("""
        SELECT o FROM PosOrder o
        WHERE o.createdAt >= :from AND o.createdAt < :to
        """)
    List<PosOrder> findOrdersInRange(@Param("from") Instant from, @Param("to") Instant to);

    @Query("""
        SELECT o FROM PosOrder o
        WHERE LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :q, '%'))
           OR LOWER(COALESCE(o.cashierName, '')) LIKE LOWER(CONCAT('%', :q, '%'))
        ORDER BY o.createdAt DESC
        """)
    List<PosOrder> searchOrders(@Param("q") String q);
}
