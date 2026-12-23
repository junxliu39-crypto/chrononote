package com.chrononote.module.account.controller;

import com.chrononote.common.api.ApiResponse;
import com.chrononote.common.api.PageResult;
import com.chrononote.module.account.dto.AccountAdjustRequest;
import com.chrononote.module.account.dto.AccountCreateRequest;
import com.chrononote.module.account.dto.AccountStatusRequest;
import com.chrononote.module.account.dto.AccountUpdateRequest;
import com.chrononote.module.account.service.AccountService;
import com.chrononote.module.account.vo.AccountLedgerVO;
import com.chrononote.module.account.vo.AccountSummaryVO;
import com.chrononote.module.account.vo.AccountVO;
import com.chrononote.module.account.vo.ReconcileResultVO;
import com.chrononote.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    public ApiResponse<AccountSummaryVO> list(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam Long bookId,
            @RequestParam(defaultValue = "false") boolean includeHidden) {
        return ApiResponse.ok(accountService.listAccounts(currentUser.userId(), bookId, includeHidden));
    }

    @PostMapping
    public ApiResponse<AccountVO> create(
            @AuthenticationPrincipal CurrentUser currentUser,
            @Valid @RequestBody AccountCreateRequest req) {
        return ApiResponse.ok(accountService.createAccount(currentUser.userId(), req));
    }

    @PutMapping("/{id}")
    public ApiResponse<AccountVO> update(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @Valid @RequestBody AccountUpdateRequest req) {
        return ApiResponse.ok(accountService.updateAccount(currentUser.userId(), id, req));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<AccountVO> updateStatus(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @Valid @RequestBody AccountStatusRequest req) {
        return ApiResponse.ok(accountService.updateStatus(currentUser.userId(), id, req.status()));
    }

    @GetMapping("/{id}/ledger")
    public ApiResponse<PageResult<AccountLedgerVO>> ledger(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize) {
        return ApiResponse.ok(accountService.listLedgers(currentUser.userId(), id, pageNum, pageSize));
    }

    @PostMapping("/{id}/adjust")
    public ResponseEntity<String> adjust(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody AccountAdjustRequest req) {
        String json = accountService.adjustBalanceIdempotent(currentUser.userId(), id, req, idempotencyKey);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(json);
    }

    @GetMapping("/{id}/reconcile")
    public ApiResponse<ReconcileResultVO> reconcile(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long id) {
        return ApiResponse.ok(accountService.reconcile(currentUser.userId(), id));
    }
}
