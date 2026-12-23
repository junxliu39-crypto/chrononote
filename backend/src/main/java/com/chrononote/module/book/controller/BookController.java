package com.chrononote.module.book.controller;

import com.chrononote.common.api.ApiResponse;
import com.chrononote.module.book.dto.BookCreateRequest;
import com.chrononote.module.book.dto.BookUpdateRequest;
import com.chrononote.module.book.service.BookService;
import com.chrononote.module.book.vo.BookVO;
import com.chrononote.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/books")
public class BookController {

    private final BookService bookService;

    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    @GetMapping
    public ApiResponse<List<BookVO>> list(@AuthenticationPrincipal CurrentUser currentUser) {
        return ApiResponse.ok(bookService.listUserBooks(currentUser.userId()));
    }

    @PostMapping
    public ApiResponse<BookVO> create(
            @AuthenticationPrincipal CurrentUser currentUser,
            @Valid @RequestBody BookCreateRequest req) {
        return ApiResponse.ok(bookService.createBook(currentUser.userId(), req));
    }

    @PutMapping("/{id}")
    public ApiResponse<BookVO> update(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @Valid @RequestBody BookUpdateRequest req) {
        return ApiResponse.ok(bookService.updateBook(currentUser.userId(), id, req));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id) {
        bookService.deleteBook(currentUser.userId(), id);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/default")
    public ApiResponse<Void> setDefault(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id) {
        bookService.setDefaultBook(currentUser.userId(), id);
        return ApiResponse.ok();
    }
}
