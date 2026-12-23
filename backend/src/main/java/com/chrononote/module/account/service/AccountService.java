package com.chrononote.module.account.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chrononote.common.api.ApiResponse;
import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.api.PageResult;
import com.chrononote.common.enums.LedgerDirection;
import com.chrononote.common.enums.LedgerType;
import com.chrononote.common.enums.MemberRole;
import com.chrononote.common.exception.BusinessException;
import com.chrononote.common.util.MoneyUtils;
import com.chrononote.module.account.dto.AccountAdjustRequest;
import com.chrononote.module.account.dto.AccountCreateRequest;
import com.chrononote.module.account.dto.AccountUpdateRequest;
import com.chrononote.module.account.entity.AppAccount;
import com.chrononote.module.account.entity.AppAccountLedger;
import com.chrononote.module.account.mapper.AppAccountLedgerMapper;
import com.chrononote.module.account.mapper.AppAccountMapper;
import com.chrononote.module.account.vo.AccountLedgerVO;
import com.chrononote.module.account.vo.AccountSummaryVO;
import com.chrononote.module.account.vo.AccountVO;
import com.chrononote.module.account.vo.ReconcileResultVO;
import com.chrononote.module.audit.service.OperationLogService;
import com.chrononote.module.idempotency.entity.AppIdempotencyKey;
import com.chrononote.module.idempotency.service.IdempotencyService;
import com.chrononote.security.BookAuthorizationService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class AccountService {

    private final AppAccountMapper accountMapper;
    private final AppAccountLedgerMapper ledgerMapper;
    private final LedgerDomainService ledgerDomainService;
    private final BookAuthorizationService authService;
    private final OperationLogService operationLogService;
    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;

    public AccountService(
            AppAccountMapper accountMapper,
            AppAccountLedgerMapper ledgerMapper,
            LedgerDomainService ledgerDomainService,
            BookAuthorizationService authService,
            OperationLogService operationLogService,
            IdempotencyService idempotencyService,
            ObjectMapper objectMapper) {
        this.accountMapper = accountMapper;
        this.ledgerMapper = ledgerMapper;
        this.ledgerDomainService = ledgerDomainService;
        this.authService = authService;
        this.operationLogService = operationLogService;
        this.idempotencyService = idempotencyService;
        this.objectMapper = objectMapper;
    }

    public AccountSummaryVO listAccounts(Long userId, Long bookId, boolean includeHidden) {
        authService.requireBookAccess(userId, bookId, MemberRole.OWNER);
        LambdaQueryWrapper<AppAccount> wrapper = new LambdaQueryWrapper<AppAccount>()
                .eq(AppAccount::getBookId, bookId);
        if (!includeHidden) {
            wrapper.eq(AppAccount::getIsHidden, 0);
        }
        wrapper.orderByDesc(AppAccount::getIsDefault)
                .orderByAsc(AppAccount::getId);

        List<AppAccount> rows = accountMapper.selectList(wrapper);
        BigDecimal total = MoneyUtils.zero();
        for (AppAccount row : rows) {
            if (Integer.valueOf(1).equals(row.getStatus())) {
                total = MoneyUtils.scale(total.add(MoneyUtils.scale(row.getCurrentBalance())));
            }
        }
        return new AccountSummaryVO(total, rows.stream().map(this::toVO).toList());
    }

    @Transactional(rollbackFor = Exception.class)
    public AccountVO createAccount(Long userId, AccountCreateRequest req) {
        authService.requireBookAccess(userId, req.bookId(), MemberRole.OWNER);
        BigDecimal initial = MoneyUtils.scale(req.initialBalance());
        boolean makeDefault = Boolean.TRUE.equals(req.isDefault());
        if (makeDefault) {
            clearBookDefault(req.bookId());
        }

        AppAccount account = new AppAccount();
        account.setBookId(req.bookId());
        account.setAccountName(req.accountName().trim());
        account.setAccountType(req.accountType().name());
        account.setCurrencyCode("CNY");
        account.setInitialBalance(initial);
        account.setCurrentBalance(MoneyUtils.zero());
        account.setVersion(0);
        account.setIcon(req.icon() != null ? req.icon().trim() : "wallet-o");
        account.setColor(req.color() != null ? req.color().trim() : "#1E4E79");
        account.setIsDefault(makeDefault ? 1 : 0);
        account.setIsHidden(Boolean.TRUE.equals(req.isHidden()) ? 1 : 0);
        account.setStatus(1);
        account.setDeleted(0);
        accountMapper.insert(account);

        if (initial.compareTo(BigDecimal.ZERO) > 0) {
            ledgerDomainService.postLedger(account, null, LedgerType.OPENING, LedgerDirection.IN, initial, "期初余额");
        } else if (initial.compareTo(BigDecimal.ZERO) < 0) {
            ledgerDomainService.postLedger(account, null, LedgerType.OPENING, LedgerDirection.OUT, initial.abs(), "期初余额");
        }
        return toVO(account);
    }

    @Transactional(rollbackFor = Exception.class)
    public AccountVO updateAccount(Long userId, Long accountId, AccountUpdateRequest req) {
        AppAccount account = requireOwnedAccount(userId, accountId);
        // Use explicit metadata-only update wrapper so current_balance/version can never be overwritten
        LambdaUpdateWrapper<AppAccount> wrapper = new LambdaUpdateWrapper<AppAccount>()
                .eq(AppAccount::getId, account.getId())
                .eq(AppAccount::getBookId, account.getBookId());
        if (req.accountName() != null && !req.accountName().isBlank()) {
            wrapper.set(AppAccount::getAccountName, req.accountName().trim());
        }
        if (req.accountType() != null) {
            wrapper.set(AppAccount::getAccountType, req.accountType().name());
        }
        if (req.icon() != null) {
            wrapper.set(AppAccount::getIcon, req.icon().trim());
        }
        if (req.color() != null) {
            wrapper.set(AppAccount::getColor, req.color().trim());
        }
        if (req.isHidden() != null) {
            wrapper.set(AppAccount::getIsHidden, req.isHidden() ? 1 : 0);
        }
        if (Boolean.TRUE.equals(req.isDefault())) {
            clearBookDefault(account.getBookId());
            wrapper.set(AppAccount::getIsDefault, 1);
        } else if (Boolean.FALSE.equals(req.isDefault())) {
            wrapper.set(AppAccount::getIsDefault, 0);
        }
        accountMapper.update(new AppAccount(), wrapper);
        return toVO(accountMapper.selectById(account.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public AccountVO updateStatus(Long userId, Long accountId, Integer status) {
        AppAccount account = requireOwnedAccount(userId, accountId);
        accountMapper.update(new AppAccount(), new LambdaUpdateWrapper<AppAccount>()
                .eq(AppAccount::getId, account.getId())
                .eq(AppAccount::getBookId, account.getBookId())
                .set(AppAccount::getStatus, status));
        return toVO(accountMapper.selectById(account.getId()));
    }

    public PageResult<AccountLedgerVO> listLedgers(Long userId, Long accountId, long pageNum, long pageSize) {
        requireOwnedAccount(userId, accountId);
        Page<AppAccountLedger> page = ledgerMapper.selectPage(
                new Page<>(pageNum, pageSize),
                new LambdaQueryWrapper<AppAccountLedger>()
                        .eq(AppAccountLedger::getAccountId, accountId)
                        .orderByDesc(AppAccountLedger::getCreatedAt)
                        .orderByDesc(AppAccountLedger::getId));
        List<AccountLedgerVO> records = page.getRecords().stream()
                .map(l -> new AccountLedgerVO(
                        l.getId(), l.getBookId(), l.getAccountId(), l.getTransactionId(),
                        l.getLedgerType(), l.getDirection(), l.getAmount(), l.getCurrencyCode(),
                        l.getBalanceBefore(), l.getBalanceAfter(), l.getRemark(), l.getCreatedAt()))
                .toList();
        return PageResult.of(records, page.getTotal(), pageNum, pageSize);
    }

    @Transactional(rollbackFor = Exception.class)
    public String adjustBalanceIdempotent(Long userId, Long accountId, AccountAdjustRequest req, String rawKey) {
        // Authorization MUST run before idempotency replay to prevent cross-account IDOR bypass
        AppAccount preCheck = requireOwnedAccount(userId, accountId);
        String path = "/api/accounts/" + accountId + "/adjust";
        String key = idempotencyService.normalizeKey(rawKey);
        Optional<AppIdempotencyKey> existing = idempotencyService.findExisting(userId, key, path);
        if (existing.isPresent()) {
            return existing.get().getResponseBody();
        }
        Map<Long, AppAccount> locked = ledgerDomainService.lockAccountsAscending(List.of(preCheck.getId()));
        AppAccount account = locked.get(preCheck.getId());

        BigDecimal before = MoneyUtils.scale(account.getCurrentBalance());
        BigDecimal target = MoneyUtils.scale(req.actualBalance());
        BigDecimal diff = MoneyUtils.scale(target.subtract(before));
        String reason = (req.reason() != null && !req.reason().isBlank()) ? req.reason().trim() : "余额调整";

        if (diff.compareTo(BigDecimal.ZERO) > 0) {
            ledgerDomainService.postLedger(account, null, LedgerType.ADJUSTMENT, LedgerDirection.IN, diff, reason);
        } else if (diff.compareTo(BigDecimal.ZERO) < 0) {
            ledgerDomainService.postLedger(account, null, LedgerType.ADJUSTMENT, LedgerDirection.OUT, diff.abs(), reason);
        }
        if (diff.compareTo(BigDecimal.ZERO) != 0) {
            operationLogService.record(
                    account.getBookId(), userId, "ACCOUNT", account.getId(), "ADJUST_BALANCE",
                    Map.of("currentBalance", before),
                    Map.of("currentBalance", target),
                    reason);
        }

        String json = serializeResponse(ApiResponse.ok(toVO(account)));
        idempotencyService.save(userId, key, "/api/accounts/" + accountId + "/adjust", 200, json);
        return json;
    }

    public ReconcileResultVO reconcile(Long userId, Long accountId) {
        AppAccount account = requireOwnedAccount(userId, accountId);
        return ledgerDomainService.reconcileAccount(account.getBookId(), account.getId());
    }

    private AppAccount requireOwnedAccount(Long userId, Long accountId) {
        AppAccount account = accountMapper.selectById(accountId);
        if (account == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "账户不存在");
        }
        authService.requireBookAccess(userId, account.getBookId(), MemberRole.OWNER);
        return account;
    }

    private void clearBookDefault(Long bookId) {
        accountMapper.update(new AppAccount(), new LambdaUpdateWrapper<AppAccount>()
                .eq(AppAccount::getBookId, bookId)
                .set(AppAccount::getIsDefault, 0));
    }

    private String serializeResponse(ApiResponse<AccountVO> response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "响应序列化失败");
        }
    }

    private AccountVO toVO(AppAccount a) {
        return new AccountVO(
                a.getId(), a.getBookId(), a.getAccountName(), a.getAccountType(),
                a.getCurrencyCode(), a.getInitialBalance(), a.getCurrentBalance(),
                a.getIcon(), a.getColor(), a.getIsDefault(), a.getIsHidden(), a.getStatus(), a.getCreatedAt()
        );
    }
}
