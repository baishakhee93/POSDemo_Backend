package com.pos.repository;

import com.pos.entity.StockCount;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockCountRepository extends JpaRepository<StockCount, Long> {}
