package com.pos.unit.service;

import com.pos.service.*;

import com.pos.dto.CategoryDtos.CategoryRequest;
import com.pos.dto.CategoryDtos.CategoryResponse;
import com.pos.entity.Category;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.CategoryRepository;
import com.pos.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock private CategoryRepository categoryRepository;
    @Mock private ProductRepository productRepository;

    @InjectMocks
    private CategoryService categoryService;

    @Test
    void createAndFindAllWorkCorrectly() {
        Category saved = new Category();
        saved.setId(1L);
        saved.setName("Beverages");
        saved.setDescription("Drinks");
        when(categoryRepository.existsByNameIgnoreCase("Beverages")).thenReturn(false);
        when(categoryRepository.save(any(Category.class))).thenReturn(saved);
        when(categoryRepository.findAll()).thenReturn(List.of(saved));

        CategoryResponse created = categoryService.create(new CategoryRequest(" Beverages ", "Drinks"));
        assertThat(created.name()).isEqualTo("Beverages");
        assertThat(categoryService.findAll()).hasSize(1);
    }

    @Test
    void createThrowsConflictOnDuplicateName() {
        when(categoryRepository.existsByNameIgnoreCase("Snacks")).thenReturn(true);

        assertThatThrownBy(() -> categoryService.create(new CategoryRequest("Snacks", null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void deleteThrowsConflictWhenProductsExistAndNotFoundWhenMissing() {
        Category c = new Category();
        c.setId(5L);
        when(categoryRepository.findById(5L)).thenReturn(Optional.of(c));
        when(productRepository.existsByCategoryId(5L)).thenReturn(true);

        assertThatThrownBy(() -> categoryService.delete(5L)).isInstanceOf(ConflictException.class);

        when(categoryRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> categoryService.findById(99L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
