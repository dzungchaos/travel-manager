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

/**
 * Controller layer: plain CRUD for categories under {@code /api/v1/finance/categories}, all
 * behind the Gateway and requiring {@code Authorization: Bearer <access_token>}.
 *
 * <p><b>Which client calls this vs. {@code /sync}:</b> {@code web-app}'s "Chi tiêu cá nhân"
 * category screen (not offline-first) calls these endpoints directly, and so does {@code
 * mobile-app} whenever it is online and the user is editing a category interactively (immediate
 * feedback, immediate error if invalid). What {@code mobile-app} does <b>not</b> do is route its
 * *offline* queue through here — a category created or edited while the phone had no network is
 * queued locally and only reaches the server later, batched, through {@code SyncController}'s
 * {@code POST /sync}, which applies last-write-wins merge semantics instead of these endpoints'
 * plain overwrite semantics. See this repo's {@code README.md} §"Cơ chế đồng bộ offline" for the
 * full rationale.
 */
@RestController
@RequestMapping("/api/v1/finance/categories")
public class CategoryController {

    private final CategoryService categoryService;

    /** @param categoryService delegate holding all category business logic. */
    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    /**
     * {@code GET /api/v1/finance/categories} — lists the caller's active categories. Called when
     * the category screen (web-app) or the category picker inside the transaction form
     * (web-app, and mobile-app when online) loads. On a user's very first call ever, the backend
     * transparently seeds 10 default categories before returning (see {@code
     * CategoryService#listCategories}) — the client does not need to special-case a first run.
     *
     * @param authentication injected by Spring Security; carries the JWT subject as the user id.
     * @return 200 with the caller's active (non-deleted) categories, ordered by name.
     */
    @GetMapping
    public ResponseEntity<List<CategoryResponse>> list(Authentication authentication) {
        return ResponseEntity.ok(categoryService.listCategories(currentUserId(authentication)));
    }

    /**
     * {@code POST /api/v1/finance/categories} — creates a category. Called when the user submits
     * the "new category" form.
     *
     * @param authentication injected by Spring Security; carries the JWT subject as the user id.
     * @param request        {@code {name, kind, icon}}; {@code name} and {@code kind} required.
     * @return 201 with the created category.
     * @throws org.springframework.web.bind.MethodArgumentNotValidException if {@code name} is
     *          blank/too long, {@code kind} is missing, or {@code icon} is too long; mapped to
     *          HTTP 400 by {@code GlobalExceptionHandler}.
     */
    @PostMapping
    public ResponseEntity<CategoryResponse> create(Authentication authentication,
                                                     @Valid @RequestBody CategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(categoryService.createCategory(currentUserId(authentication), request));
    }

    /**
     * {@code PUT /api/v1/finance/categories/{categoryId}} — updates a category. Called when the
     * user submits an edit to an existing category's name, kind, or icon.
     *
     * @param authentication injected by Spring Security; carries the JWT subject as the user id.
     * @param categoryId     id of the category to update.
     * @param request        the new {@code {name, kind, icon}}.
     * @return 200 with the updated category.
     * @throws com.selfutil.travelmanager.finance.exception.CategoryNotFoundException if the
     *          category does not exist or does not belong to the caller; mapped to HTTP 404.
     * @throws org.springframework.web.bind.MethodArgumentNotValidException if the request body
     *          fails validation; mapped to HTTP 400.
     */
    @PutMapping("/{categoryId}")
    public ResponseEntity<CategoryResponse> update(Authentication authentication,
                                                     @PathVariable UUID categoryId,
                                                     @Valid @RequestBody CategoryRequest request) {
        return ResponseEntity.ok(categoryService.updateCategory(currentUserId(authentication), categoryId, request));
    }

    /**
     * {@code DELETE /api/v1/finance/categories/{categoryId}} — soft-deletes a category. Called
     * when the user confirms deleting a category. Existing transactions keep pointing at the
     * deleted category's id and still show its name in historical reports (see {@code
     * CategoryService#deleteCategory}); only the category disappears from pick lists.
     *
     * @param authentication injected by Spring Security; carries the JWT subject as the user id.
     * @param categoryId     id of the category to delete.
     * @return 204 with no body.
     * @throws com.selfutil.travelmanager.finance.exception.CategoryNotFoundException if the
     *          category does not exist or does not belong to the caller; mapped to HTTP 404.
     */
    @DeleteMapping("/{categoryId}")
    public ResponseEntity<Void> delete(Authentication authentication, @PathVariable UUID categoryId) {
        categoryService.deleteCategory(currentUserId(authentication), categoryId);
        return ResponseEntity.noContent().build();
    }
}
