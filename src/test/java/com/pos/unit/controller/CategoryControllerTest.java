package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.dto.CategoryDtos.CategoryRequest;
import com.pos.dto.CategoryDtos.CategoryResponse;
import com.pos.entity.Category;
import com.pos.repository.CategoryRepository;
import com.pos.service.CategoryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CategoryControllerTest {

    @Mock private CategoryService categoryService;
    @Mock private CategoryRepository categoryRepository;

    @InjectMocks
    private CategoryController controller;

    @Test
    void treeBuildsParentChildHierarchyAndCrudDelegatesToService() {
        Category parent = new Category();
        parent.setId(1L);
        parent.setName("Drinks");
        Category child = new Category();
        child.setId(2L);
        child.setName("Coffee");
        child.setParentId(1L);

        when(categoryRepository.findAll()).thenReturn(List.of(parent, child));
        when(categoryService.create(any())).thenReturn(new CategoryResponse(1L, "Drinks", "All drinks", Instant.now()));

        List<CategoryController.CategoryTreeNode> tree = controller.tree();
        assertThat(tree).hasSize(1);
        assertThat(tree.get(0).children()).hasSize(1);
        assertThat(tree.get(0).children().get(0).name()).isEqualTo("Coffee");

        var created = controller.create(new CategoryRequest("Drinks", "All drinks"));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void createBulkCreatesMultipleCategoriesAndReportsErrors() {
        when(categoryService.create(new CategoryRequest("Grocery", "Daily essentials")))
                .thenReturn(new CategoryResponse(10L, "Grocery", "Daily essentials", Instant.now()));
        when(categoryService.create(new CategoryRequest("Duplicate", null)))
                .thenThrow(new IllegalStateException("Already exists"));

        var res = controller.createBulk(List.of(
                new CategoryRequest("Grocery", "Daily essentials"),
                new CategoryRequest("Duplicate", null)
        ));

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(res.getBody()).containsEntry("createdCount", 1);
        assertThat(res.getBody()).containsEntry("errorCount", 1);
    }
}
