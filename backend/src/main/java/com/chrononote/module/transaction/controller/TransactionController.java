package com.chrononote.module.transaction.controller;

import com.chrononote.common.api.ApiResponse;
import com.chrononote.common.api.PageResult;
import com.chrononote.module.transaction.dto.TransactionCreateRequest;
import com.chrononote.module.transaction.dto.TransactionQueryRequest;
import com.chrononote.module.transaction.dto.TransactionUpdateRequest;
import com.chrononote.module.transaction.dto.TransferCreateRequest;
import com.chrononote.module.transaction.service.TransactionApplicationService;
import com.chrononote.module.transaction.vo.TransactionDetailVO;
import com.chrononote.module.transaction.vo.TransactionVO;
import com.chrononote.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionApplicationService transactionService;

    public TransactionController(TransactionApplicationService transactionService) {
        this.transactionService = transactionService;
    }

    @GetMapping
    public ApiResponse<PageResult<TransactionVO>> list(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam Long bookId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean includeReversed,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize) {
        TransactionQueryRequest q = new TransactionQueryRequest(
                bookId, startDate, endDate, type, categoryId, accountId,
                minAmount, maxAmount, keyword, includeReversed, pageNum, pageSize);
        return ApiResponse.ok(transactionService.listTransactions(currentUser.userId(), q));
    }

    @GetMapping("/{id}")
    public ApiResponse<TransactionDetailVO> detail(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id) {
        return ApiResponse.ok(transactionService.getDetail(currentUser.userId(), id));
    }

    @PostMapping
    public ResponseEntity<String> create(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody TransactionCreateRequest req) {
        String json = transactionService.createTransactionIdempotent(currentUser.userId(), req, idempotencyKey);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(json);
    }

    @PostMapping("/transfer")
    public ResponseEntity<String> transfer(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody TransferCreateRequest req) {
        String json = transactionService.createTransferIdempotent(currentUser.userId(), req, idempotencyKey);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(json);
    }

    @PutMapping("/{id}")
    public ApiResponse<TransactionVO> update(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @Valid @RequestBody TransactionUpdateRequest req) {
        return ApiResponse.ok(transactionService.updateTransaction(currentUser.userId(), id, req));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id) {
        transactionService.deleteTransaction(currentUser.userId(), id);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/reverse")
    public ApiResponse<Void> reverse(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id) {
        transactionService.reverseTransaction(currentUser.userId(), id);
        return ApiResponse.ok();
    }
}
