package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.Brand;
import com.pos.exception.ConflictException;
import com.pos.repository.BrandRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BrandControllerTest {

    @Mock private BrandRepository brandRepository;
    @InjectMocks private BrandController controller;

    @Test
    void listCreateUpdateAndDeleteBrand() {
        Brand b = new Brand();
        b.setId(1L);
        b.setName("Amul");
        when(brandRepository.findAll()).thenReturn(List.of(b));
        when(brandRepository.existsByNameIgnoreCase("Amul")).thenReturn(false);
        when(brandRepository.save(any(Brand.class))).thenReturn(b);
        when(brandRepository.findById(1L)).thenReturn(Optional.of(b));

        assertThat(controller.list()).hasSize(1);
        assertThat(controller.create(new BrandController.BrandRequest("Amul", "Dairy", true)).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        assertThat(controller.update(1L, new BrandController.BrandRequest("Amul", "Updated", true)).getName())
                .isEqualTo("Amul");
        controller.delete(1L);
        verify(brandRepository).delete(b);
    }

    @Test
    void createRejectsDuplicateBrand() {
        when(brandRepository.existsByNameIgnoreCase("Amul")).thenReturn(true);
        assertThatThrownBy(() -> controller.create(new BrandController.BrandRequest("Amul", null, true)))
                .isInstanceOf(ConflictException.class);
    }
}
