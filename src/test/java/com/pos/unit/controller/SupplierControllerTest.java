package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.Supplier;
import com.pos.repository.SupplierRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SupplierControllerTest {

    @Mock private SupplierRepository supplierRepository;
    @InjectMocks private SupplierController controller;

    @Test
    void crudAndArchiveSupplierWork() {
        Supplier s = new Supplier();
        s.setName("Metro");
        when(supplierRepository.findAllByArchivedFalse()).thenReturn(List.of(s));
        when(supplierRepository.save(any(Supplier.class))).thenReturn(s);
        when(supplierRepository.findById(1L)).thenReturn(Optional.of(s));

        assertThat(controller.list()).hasSize(1);
        assertThat(controller.create(new SupplierController.SupplierRequest("Metro", "Raj", "999", "a@b.com", "27AA", "Pune")).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        controller.archive(1L);
        assertThat(s.isArchived()).isTrue();
    }
}
