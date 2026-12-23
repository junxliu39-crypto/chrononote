package com.chrononote.module.category.controller;

import com.chrononote.common.api.ApiResponse;
import com.chrononote.module.category.dto.CategoryCreateRequest;
import com.chrononote.module.category.dto.CategoryStatusRequest;
import com.chrononote.module.category.dto.CategoryUpdateRequest;
import com.chrononote.module.category.service.CategoryService;
import com.chrononote.module.category.vo.CategoryVO;
import com.chrononote.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    public ApiResponse<List<CategoryVO>> list(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam Long bookId,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "false") boolean includeDisabled) {
        return ApiResponse.ok(categoryService.listTree(currentUser.userId(), bookId, type, includeDisabled));
    }

    @PostMapping
    public ApiResponse<CategoryVO> create(
            @AuthenticationPrincipal CurrentUser currentUser,
            @Valid @RequestBody CategoryCreateRequest req) {
        return ApiResponse.ok(categoryService.create(currentUser.userId(), req));
    }

    @PutMapping("/{id}")
    public ApiResponse<CategoryVO> update(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @Valid @RequestBody CategoryUpdateRequest req) {
        return ApiResponse.ok(categoryService.update(currentUser.userId(), id, req));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<CategoryVO> updateStatus(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @Valid @RequestBody CategoryStatusRequest req) {
        return ApiResponse.ok(categoryService.updateStatus(currentUser.userId(), id, req.status()));
    }
}
