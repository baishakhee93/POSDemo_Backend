package com.pos.repository;

import com.pos.entity.Store;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface StoreRepository extends JpaRepository<Store, Long> {
    Optional<Store> findByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCase(String code);
    List<Store> findAllByStatusIgnoreCase(String status);
}
