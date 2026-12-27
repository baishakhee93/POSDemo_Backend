package com.pos.repository;

import com.pos.entity.InvoiceTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceTemplateRepository extends JpaRepository<InvoiceTemplate, Long> {}
