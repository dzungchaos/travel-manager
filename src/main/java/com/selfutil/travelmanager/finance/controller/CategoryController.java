package com.selfutil.travelmanager.finance.controller;

import com.selfutil.travelmanager.finance.dto.request.CategoryRequest;
import com.selfutil.travelmanager.finance.dto.response.CategoryResponse;
import com.selfutil.travelmanager.finance.service.CategoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

import static com.selfutil.travelmanager.finance.util.AuthUtils.currentUserId;

@RestController
@RequestMapping("/api/v1/finance/categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    public ResponseEntity<List<CategoryResponse>> list(Authentication authentication) {
        return ResponseEntity.ok(categoryService.listCategories(currentUserId(authentication)));
    }

    @PostMapping
    public ResponseEntity<CategoryResponse> create(Authentication authentication,
                                                     @Valid @RequestBody CategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(categoryService.createCategory(currentUserId(authentication), request));
    }

    @PutMapping("/{categoryId}")
    public ResponseEntity<CategoryResponse> update(Authentication authentication,
                                                     @PathVariable UUID categoryId,
                                                     @Valid @RequestBody CategoryRequest request) {
        return ResponseEntity.ok(categoryService.updateCategory(currentUserId(authentication), categoryId, request));
    }

    @DeleteMapping("/{categoryId}")
    public ResponseEntity<Void> delete(Authentication authentication, @PathVariable UUID categoryId) {
        categoryService.deleteCategory(currentUserId(authentication), categoryId);
        return ResponseEntity.noContent().build();
    }
}
