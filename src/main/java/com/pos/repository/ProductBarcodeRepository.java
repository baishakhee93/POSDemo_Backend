package com.pos.repository;

import com.pos.entity.ProductBarcode;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ProductBarcodeRepository extends JpaRepository<ProductBarcode, Long> {
    Optional<ProductBarcode> findByBarcode(String barcode);
    boolean existsByBarcode(String barcode);
}
