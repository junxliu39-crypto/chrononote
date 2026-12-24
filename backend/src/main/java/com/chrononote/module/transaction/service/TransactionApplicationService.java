package com.chrononote.module.transaction.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chrononote.common.api.ApiResponse;
import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.api.PageResult;
import com.chrononote.common.enums.*;
import com.chrononote.common.exception.BusinessException;
import com.chrononote.common.util.MoneyUtils;
import com.chrononote.common.util.TransactionNoGenerator;
import com.chrononote.module.account.entity.AppAccount;
import com.chrononote.module.account.mapper.AppAccountMapper;
import com.chrononote.module.account.service.LedgerDomainService;
import com.chrononote.module.audit.entity.AppOperationLog;
import com.chrononote.module.audit.service.OperationLogService;
import com.chrononote.module.category.entity.AppCategory;
import com.chrononote.module.category.mapper.AppCategoryMapper;
import com.chrononote.module.idempotency.entity.AppIdempotencyKey;
import com.chrononote.module.idempotency.service.IdempotencyService;
import com.chrononote.module.transaction.dto.TransactionCreateRequest;
import com.chrononote.module.transaction.dto.TransactionQueryRequest;
import com.chrononote.module.transaction.dto.TransactionUpdateRequest;
import com.chrononote.module.transaction.dto.TransferCreateRequest;
import com.chrononote.module.transaction.entity.AppTransaction;
import com.chrononote.module.transaction.entity.AppTransfer;
import com.chrononote.module.transaction.mapper.AppTransactionMapper;
import com.chrononote.module.transaction.mapper.AppTransferMapper;
import com.chrononote.module.transaction.vo.OperationLogVO;
import com.chrononote.module.transaction.vo.TransactionDetailVO;
import com.chrononote.module.transaction.vo.TransactionVO;
import com.chrononote.security.BookAuthorizationService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class TransactionApplicationService {

    private final AppTransactionMapper transactionMapper;
    private final AppTransferMapper transferMapper;
    private final AppAccountMapper accountMapper;
    private final AppCategoryMapper categoryMapper;
    private final LedgerDomainService ledgerDomainService;
    private final BookAuthorizationService authService;
    private final OperationLogService operationLogService;
    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;

    public TransactionApplicationService(
            AppTransactionMapper transactionMapper,
            AppTransferMapper transferMapper,
            AppAccountMapper accountMapper,
            AppCategoryMapper categoryMapper,
            LedgerDomainService ledgerDomainService,
            BookAuthorizationService authService,
            OperationLogService operationLogService,
            IdempotencyService idempotencyService,
            ObjectMapper objectMapper) {
        this.transactionMapper = transactionMapper;
        this.transferMapper = transferMapper;
        this.accountMapper = accountMapper;
        this.categoryMapper = categoryMapper;
        this.ledgerDomainService = ledgerDomainService;
        this.authService = authService;
        this.operationLogService = operationLogService;
        this.idempotencyService = idempotencyService;
        this.objectMapper = objectMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public String createTransactionIdempotent(Long userId, TransactionCreateRequest req, String rawKey) {
        authService.requireBookAccess(userId, req.bookId(), MemberRole.OWNER);
        String path = "/api/transactions";
        String key = idempotencyService.normalizeKey(rawKey);
        Optional<AppIdempotencyKey> existing = idempotencyService.findExisting(userId, key, path);
        if (existing.isPresent()) {
            return existing.get().getResponseBody();
        }
        if (req.transactionType() != TransactionType.EXPENSE && req.transactionType() != TransactionType.INCOME) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "仅支持支出或收入类型，转账请使用转账接口");
        }
        BigDecimal amount = MoneyUtils.requirePositive(req.amount(), "交易金额");
        AppCategory category = requireValidCategory(req.bookId(), req.categoryId(), req.transactionType());

        AppAccount preAcc = accountMapper.selectById(req.accountId());
        requireActiveAccountInBook(preAcc, req.bookId());
        Map<Long, AppAccount> locked = ledgerDomainService.lockAccountsAscending(List.of(req.accountId()));
        AppAccount account = requireActiveAccountInBook(locked.get(req.accountId()), req.bookId());

        AppTransaction tx = new AppTransaction();
        tx.setTransactionNo(TransactionNoGenerator.next());
        tx.setBookId(req.bookId());
        tx.setUserId(userId);
        tx.setTransactionType(req.transactionType().name());
        tx.setCategoryId(category.getId());
        tx.setAccountId(account.getId());
        tx.setAmount(amount);
        tx.setCurrencyCode(account.getCurrencyCode());
        tx.setTransactionDate(req.transactionDate());
        tx.setMerchant(trimToNull(req.merchant()));
        tx.setRemark(trimToNull(req.remark()));
        tx.setSourceType("MANUAL");
        tx.setStatus(TransactionStatus.ACTIVE.name());
        tx.setDeleted(0);
        transactionMapper.insert(tx);

        LedgerType ledgerType = req.transactionType() == TransactionType.EXPENSE ? LedgerType.EXPENSE : LedgerType.INCOME;
        LedgerDirection direction = req.transactionType() == TransactionType.EXPENSE ? LedgerDirection.OUT : LedgerDirection.IN;
        ledgerDomainService.postLedger(account, tx.getId(), ledgerType, direction, amount, tx.getRemark());

        TransactionVO vo = enrichSingle(tx, null);
        String json = serializeResponse(ApiResponse.ok(vo));
        idempotencyService.save(userId, key, "/api/transactions", 200, json);
        return json;
    }

    @Transactional(rollbackFor = Exception.class)
    public String createTransferIdempotent(Long userId, TransferCreateRequest req, String rawKey) {
        authService.requireBookAccess(userId, req.bookId(), MemberRole.OWNER);
        String path = "/api/transactions/transfer";
        String key = idempotencyService.normalizeKey(rawKey);
        Optional<AppIdempotencyKey> existing = idempotencyService.findExisting(userId, key, path);
        if (existing.isPresent()) {
            return existing.get().getResponseBody();
        }
        if (req.fromAccountId().equals(req.toAccountId())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "转出账户与转入账户不能相同");
        }
        BigDecimal amount = MoneyUtils.requirePositive(req.amount(), "转账金额");

        AppAccount preFrom = accountMapper.selectById(req.fromAccountId());
        AppAccount preTo = accountMapper.selectById(req.toAccountId());
        requireActiveAccountInBook(preFrom, req.bookId());
        requireActiveAccountInBook(preTo, req.bookId());
        Map<Long, AppAccount> locked = ledgerDomainService.lockAccountsAscending(
                List.of(req.fromAccountId(), req.toAccountId()));
        AppAccount fromAccount = requireActiveAccountInBook(locked.get(req.fromAccountId()), req.bookId());
        AppAccount toAccount = requireActiveAccountInBook(locked.get(req.toAccountId()), req.bookId());

        AppTransaction tx = new AppTransaction();
        tx.setTransactionNo(TransactionNoGenerator.next());
        tx.setBookId(req.bookId());
        tx.setUserId(userId);
        tx.setTransactionType(TransactionType.TRANSFER.name());
        tx.setAccountId(fromAccount.getId());
        tx.setAmount(amount);
        tx.setCurrencyCode(fromAccount.getCurrencyCode());
        tx.setTransactionDate(req.transactionDate());
        tx.setRemark(trimToNull(req.remark()));
        tx.setSourceType("MANUAL");
        tx.setStatus(TransactionStatus.ACTIVE.name());
        tx.setDeleted(0);
        transactionMapper.insert(tx);

        AppTransfer transfer = new AppTransfer();
        transfer.setTransactionId(tx.getId());
        transfer.setBookId(req.bookId());
        transfer.setFromAccountId(fromAccount.getId());
        transfer.setToAccountId(toAccount.getId());
        transfer.setAmount(amount);
        transfer.setFeeAmount(MoneyUtils.zero());
        transferMapper.insert(transfer);

        String remark = tx.getRemark() != null ? tx.getRemark() : "账户转账";
        ledgerDomainService.postLedger(fromAccount, tx.getId(), LedgerType.TRANSFER_OUT, LedgerDirection.OUT, amount, remark);
        ledgerDomainService.postLedger(toAccount, tx.getId(), LedgerType.TRANSFER_IN, LedgerDirection.IN, amount, remark);

        TransactionVO vo = enrichSingle(tx, transfer);
        String json = serializeResponse(ApiResponse.ok(vo));
        idempotencyService.save(userId, key, "/api/transactions/transfer", 200, json);
        return json;
    }

    @Transactional(rollbackFor = Exception.class)
    public TransactionVO updateTransaction(Long userId, Long id, TransactionUpdateRequest req) {
        // Lock transaction row BEFORE account locks to serialize concurrent update/delete/reverse
        AppTransaction tx = transactionMapper.selectByIdForUpdateIncludeDeleted(id);
        if (tx == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "交易不存在");
        }
        authService.requireBookAccess(userId, tx.getBookId(), MemberRole.OWNER);
        if (!TransactionStatus.ACTIVE.name().equals(tx.getStatus()) || Integer.valueOf(1).equals(tx.getDeleted())) {
            throw new BusinessException(ErrorCode.CONFLICT, "仅有效状态的交易允许编辑");
        }
        boolean oldIsTransfer = TransactionType.TRANSFER.name().equals(tx.getTransactionType());
        boolean newIsTransfer = req.transactionType() == TransactionType.TRANSFER;
        if (oldIsTransfer != newIsTransfer) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持转账与收支类型原地互转，请删除后重新记录");
        }

        BigDecimal newAmount = MoneyUtils.requirePositive(req.amount(), "交易金额");
        AppTransfer oldTransfer = oldIsTransfer ? findTransferByTxId(tx.getId()) : null;
        if (oldIsTransfer && oldTransfer == null) {
            throw new BusinessException(ErrorCode.CONFLICT, "转账关联记录缺失");
        }

        List<Long> accountIdsToLock = new ArrayList<>();
        AppCategory validatedCategory = null;
        if (newIsTransfer) {
            if (req.fromAccountId() == null || req.toAccountId() == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "转账必须指定转出与转入账户");
            }
            if (req.fromAccountId().equals(req.toAccountId())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "转出账户与转入账户不能相同");
            }
            requireActiveAccountInBook(accountMapper.selectById(req.fromAccountId()), tx.getBookId());
            requireActiveAccountInBook(accountMapper.selectById(req.toAccountId()), tx.getBookId());
            accountIdsToLock.add(oldTransfer.getFromAccountId());
            accountIdsToLock.add(oldTransfer.getToAccountId());
            accountIdsToLock.add(req.fromAccountId());
            accountIdsToLock.add(req.toAccountId());
        } else {
            if (req.accountId() == null || req.categoryId() == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "账户与分类不能为空");
            }
            validatedCategory = requireValidCategory(tx.getBookId(), req.categoryId(), req.transactionType());
            requireActiveAccountInBook(accountMapper.selectById(req.accountId()), tx.getBookId());
            accountIdsToLock.add(tx.getAccountId());
            accountIdsToLock.add(req.accountId());
        }

        TransactionVO beforeSnapshot = enrichSingle(tx, oldTransfer);
        Map<Long, AppAccount> locked = ledgerDomainService.lockAccountsAscending(accountIdsToLock);
        // Reverse previous net ledger impact per account
        ledgerDomainService.reverseTransactionLedgers(tx.getBookId(), tx.getId(), locked, "编辑交易冲正");

        if (newIsTransfer) {
            AppAccount newFrom = requireActiveAccountInBook(locked.get(req.fromAccountId()), tx.getBookId());
            AppAccount newTo = requireActiveAccountInBook(locked.get(req.toAccountId()), tx.getBookId());
            String newRemark = trimToNull(req.remark());
            int affected = transactionMapper.update(new AppTransaction(), new LambdaUpdateWrapper<AppTransaction>()
                    .eq(AppTransaction::getId, tx.getId())
                    .eq(AppTransaction::getStatus, TransactionStatus.ACTIVE.name())
                    .eq(AppTransaction::getDeleted, 0)
                    .set(AppTransaction::getAccountId, newFrom.getId())
                    .set(AppTransaction::getAmount, newAmount)
                    .set(AppTransaction::getTransactionDate, req.transactionDate())
                    .set(AppTransaction::getRemark, newRemark));
            if (affected != 1) {
                throw new BusinessException(ErrorCode.CONFLICT, "交易状态已变更，请刷新重试");
            }
            tx.setAccountId(newFrom.getId());
            tx.setAmount(newAmount);
            tx.setTransactionDate(req.transactionDate());
            tx.setRemark(newRemark);

            oldTransfer.setFromAccountId(newFrom.getId());
            oldTransfer.setToAccountId(newTo.getId());
            oldTransfer.setAmount(newAmount);
            transferMapper.updateById(oldTransfer);

            String remark = newRemark != null ? newRemark : "账户转账";
            ledgerDomainService.postLedger(newFrom, tx.getId(), LedgerType.TRANSFER_OUT, LedgerDirection.OUT, newAmount, remark);
            ledgerDomainService.postLedger(newTo, tx.getId(), LedgerType.TRANSFER_IN, LedgerDirection.IN, newAmount, remark);

            TransactionVO afterSnapshot = enrichSingle(tx, oldTransfer);
            operationLogService.record(tx.getBookId(), userId, "TRANSACTION", tx.getId(), "UPDATE",
                    beforeSnapshot, afterSnapshot, "编辑转账");
            return afterSnapshot;
        } else {
            AppAccount newAccount = requireActiveAccountInBook(locked.get(req.accountId()), tx.getBookId());
            String newMerchant = trimToNull(req.merchant());
            String newRemark = trimToNull(req.remark());
            // Use explicit update wrapper so clearing merchant/remark to null persists reliably
            int affected = transactionMapper.update(new AppTransaction(), new LambdaUpdateWrapper<AppTransaction>()
                    .eq(AppTransaction::getId, tx.getId())
                    .eq(AppTransaction::getStatus, TransactionStatus.ACTIVE.name())
                    .eq(AppTransaction::getDeleted, 0)
                    .set(AppTransaction::getTransactionType, req.transactionType().name())
                    .set(AppTransaction::getCategoryId, validatedCategory.getId())
                    .set(AppTransaction::getAccountId, newAccount.getId())
                    .set(AppTransaction::getAmount, newAmount)
                    .set(AppTransaction::getTransactionDate, req.transactionDate())
                    .set(AppTransaction::getMerchant, newMerchant)
                    .set(AppTransaction::getRemark, newRemark));
            if (affected != 1) {
                throw new BusinessException(ErrorCode.CONFLICT, "交易状态已变更，请刷新重试");
            }
            tx.setTransactionType(req.transactionType().name());
            tx.setCategoryId(validatedCategory.getId());
            tx.setAccountId(newAccount.getId());
            tx.setAmount(newAmount);
            tx.setTransactionDate(req.transactionDate());
            tx.setMerchant(newMerchant);
            tx.setRemark(newRemark);

            LedgerType lt = req.transactionType() == TransactionType.EXPENSE ? LedgerType.EXPENSE : LedgerType.INCOME;
            LedgerDirection dir = req.transactionType() == TransactionType.EXPENSE ? LedgerDirection.OUT : LedgerDirection.IN;
            ledgerDomainService.postLedger(newAccount, tx.getId(), lt, dir, newAmount, newRemark);

            TransactionVO afterSnapshot = enrichSingle(tx, null);
            operationLogService.record(tx.getBookId(), userId, "TRANSACTION", tx.getId(), "UPDATE",
                    beforeSnapshot, afterSnapshot, "编辑交易");
            return afterSnapshot;
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteTransaction(Long userId, Long id) {
        cancelTransaction(userId, id, TransactionStatus.DELETED, true, "DELETE", "删除交易");
    }

    @Transactional(rollbackFor = Exception.class)
    public void reverseTransaction(Long userId, Long id) {
        cancelTransaction(userId, id, TransactionStatus.REVERSED, false, "REVERSE", "撤销交易");
    }

    private void cancelTransaction(Long userId, Long id, TransactionStatus targetStatus,
                                   boolean markDeleted, String action, String reason) {
        // Lock transaction row FIRST to prevent concurrent double-reversal
        AppTransaction tx = transactionMapper.selectByIdForUpdateIncludeDeleted(id);
        if (tx == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "交易不存在");
        }
        authService.requireBookAccess(userId, tx.getBookId(), MemberRole.OWNER);
        if (!TransactionStatus.ACTIVE.name().equals(tx.getStatus()) || Integer.valueOf(1).equals(tx.getDeleted())) {
            throw new BusinessException(ErrorCode.CONFLICT, "该交易已撤销或删除，请勿重复操作");
        }

        AppTransfer transfer = TransactionType.TRANSFER.name().equals(tx.getTransactionType())
                ? findTransferByTxId(tx.getId()) : null;
        TransactionVO beforeSnapshot = enrichSingle(tx, transfer);

        List<Long> accountIds = new ArrayList<>();
        if (transfer != null) {
            accountIds.add(transfer.getFromAccountId());
            accountIds.add(transfer.getToAccountId());
        } else if (tx.getAccountId() != null) {
            accountIds.add(tx.getAccountId());
        }
        Map<Long, AppAccount> locked = ledgerDomainService.lockAccountsAscending(accountIds);
        ledgerDomainService.reverseTransactionLedgers(tx.getBookId(), tx.getId(), locked, reason + "冲正");

        // Explicit update wrapper with ACTIVE guard so logic-deleted flag flips atomically
        int affected = transactionMapper.update(new AppTransaction(), new LambdaUpdateWrapper<AppTransaction>()
                .eq(AppTransaction::getId, tx.getId())
                .eq(AppTransaction::getStatus, TransactionStatus.ACTIVE.name())
                .eq(AppTransaction::getDeleted, 0)
                .set(AppTransaction::getStatus, targetStatus.name())
                .set(AppTransaction::getDeleted, markDeleted ? 1 : 0));
        if (affected != 1) {
            throw new BusinessException(ErrorCode.CONFLICT, "该交易已撤销或删除，请勿重复操作");
        }

        tx.setStatus(targetStatus.name());
        tx.setDeleted(markDeleted ? 1 : 0);
        operationLogService.record(tx.getBookId(), userId, "TRANSACTION", tx.getId(), action,
                beforeSnapshot, Map.of("status", targetStatus.name()), reason);
    }

    public PageResult<TransactionVO> listTransactions(Long userId, TransactionQueryRequest q) {
        authService.requireBookAccess(userId, q.bookId(), MemberRole.OWNER);
        long pageNum = Math.max(1, q.pageNum());
        long pageSize = Math.min(100, Math.max(1, q.pageSize()));

        LambdaQueryWrapper<AppTransaction> wrapper = buildFilterWrapper(q);
        Page<AppTransaction> page = transactionMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        return PageResult.of(enrichList(q.bookId(), page.getRecords()), page.getTotal(), pageNum, pageSize);
    }

    public List<TransactionVO> listForExport(Long userId, TransactionQueryRequest q) {
        authService.requireBookAccess(userId, q.bookId(), MemberRole.OWNER);
        LambdaQueryWrapper<AppTransaction> wrapper = buildFilterWrapper(q);
        wrapper.last("LIMIT 10000");
        List<AppTransaction> rows = transactionMapper.selectList(wrapper);
        return enrichList(q.bookId(), rows);
    }

    public TransactionDetailVO getDetail(Long userId, Long id) {
        AppTransaction tx = transactionMapper.selectByIdIncludeDeleted(id);
        if (tx == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "交易不存在");
        }
        authService.requireBookAccess(userId, tx.getBookId(), MemberRole.OWNER);
        AppTransfer transfer = TransactionType.TRANSFER.name().equals(tx.getTransactionType())
                ? findTransferByTxId(tx.getId()) : null;
        TransactionVO vo = enrichSingle(tx, transfer);
        List<OperationLogVO> logs = operationLogService.listByTarget("TRANSACTION", tx.getId()).stream()
                .map(l -> new OperationLogVO(
                        l.getId(), l.getAction(), l.getBeforeSnapshot(),
                        l.getAfterSnapshot(), l.getReason(), l.getCreatedAt()))
                .toList();
        return new TransactionDetailVO(vo, logs);
    }

    private LambdaQueryWrapper<AppTransaction> buildFilterWrapper(TransactionQueryRequest q) {
        LambdaQueryWrapper<AppTransaction> wrapper = new LambdaQueryWrapper<AppTransaction>()
                .eq(AppTransaction::getBookId, q.bookId());
        if (!q.includeReversed()) {
            wrapper.eq(AppTransaction::getStatus, TransactionStatus.ACTIVE.name());
        }
        if (q.startDate() != null) {
            wrapper.ge(AppTransaction::getTransactionDate, q.startDate().atStartOfDay());
        }
        if (q.endDate() != null) {
            // Half-open bound avoids MySQL DATETIME rounding 23:59:59.999999999 to next midnight
            wrapper.lt(AppTransaction::getTransactionDate, q.endDate().plusDays(1).atStartOfDay());
        }
        if (q.type() != null && !q.type().isBlank()) {
            wrapper.eq(AppTransaction::getTransactionType, q.type().trim().toUpperCase());
        }
        if (q.categoryId() != null) {
            List<Long> childIds = categoryMapper.selectList(new LambdaQueryWrapper<AppCategory>()
                            .eq(AppCategory::getBookId, q.bookId())
                            .eq(AppCategory::getParentId, q.categoryId()))
                    .stream().map(AppCategory::getId).toList();
            List<Long> matchIds = new ArrayList<>();
            matchIds.add(q.categoryId());
            matchIds.addAll(childIds);
            wrapper.in(AppTransaction::getCategoryId, matchIds);
        }
        if (q.accountId() != null) {
            Long accId = q.accountId();
            wrapper.and(w -> w.eq(AppTransaction::getAccountId, accId)
                    .or().apply("id IN (SELECT transaction_id FROM app_transfer WHERE book_id = {0} AND (from_account_id = {1} OR to_account_id = {1}))",
                            q.bookId(), accId));
        }
        if (q.minAmount() != null) {
            wrapper.ge(AppTransaction::getAmount, q.minAmount());
        }
        if (q.maxAmount() != null) {
            wrapper.le(AppTransaction::getAmount, q.maxAmount());
        }
        if (q.keyword() != null && !q.keyword().isBlank()) {
            String kw = q.keyword().trim();
            wrapper.and(w -> w.like(AppTransaction::getMerchant, kw)
                    .or().like(AppTransaction::getRemark, kw)
                    .or().like(AppTransaction::getTransactionNo, kw));
        }
        wrapper.orderByDesc(AppTransaction::getTransactionDate)
                .orderByDesc(AppTransaction::getId);
        return wrapper;
    }

    private List<TransactionVO> enrichList(Long bookId, List<AppTransaction> txs) {
        if (txs.isEmpty()) {
            return List.of();
        }
        Map<Long, AppCategory> catMap = categoryMapper.selectList(new LambdaQueryWrapper<AppCategory>()
                        .eq(AppCategory::getBookId, bookId))
                .stream().collect(Collectors.toMap(AppCategory::getId, c -> c));
        Map<Long, AppAccount> accMap = accountMapper.selectList(new LambdaQueryWrapper<AppAccount>()
                        .eq(AppAccount::getBookId, bookId))
                .stream().collect(Collectors.toMap(AppAccount::getId, a -> a));
        List<Long> transferIds = txs.stream()
                .filter(t -> TransactionType.TRANSFER.name().equals(t.getTransactionType()))
                .map(AppTransaction::getId).toList();
        Map<Long, AppTransfer> transferMap = transferIds.isEmpty() ? Map.of()
                : transferMapper.selectList(new LambdaQueryWrapper<AppTransfer>()
                        .in(AppTransfer::getTransactionId, transferIds))
                .stream().collect(Collectors.toMap(AppTransfer::getTransactionId, tr -> tr));

        return txs.stream().map(tx -> toVO(tx, transferMap.get(tx.getId()), catMap, accMap)).toList();
    }

    private TransactionVO enrichSingle(AppTransaction tx, AppTransfer transfer) {
        Map<Long, AppCategory> catMap = tx.getCategoryId() == null ? Map.of()
                : Optional.ofNullable(categoryMapper.selectById(tx.getCategoryId()))
                .map(c -> Map.of(c.getId(), c)).orElse(Map.of());
        Set<Long> accIds = new HashSet<>();
        if (tx.getAccountId() != null) accIds.add(tx.getAccountId());
        if (transfer != null) {
            accIds.add(transfer.getFromAccountId());
            accIds.add(transfer.getToAccountId());
        }
        Map<Long, AppAccount> accMap = accIds.isEmpty() ? Map.of()
                : accountMapper.selectList(new LambdaQueryWrapper<AppAccount>().in(AppAccount::getId, accIds))
                .stream().collect(Collectors.toMap(AppAccount::getId, a -> a));
        return toVO(tx, transfer, catMap, accMap);
    }

    private TransactionVO toVO(AppTransaction tx, AppTransfer tr,
                               Map<Long, AppCategory> catMap, Map<Long, AppAccount> accMap) {
        AppCategory cat = tx.getCategoryId() != null ? catMap.get(tx.getCategoryId()) : null;
        AppAccount acc = tx.getAccountId() != null ? accMap.get(tx.getAccountId()) : null;
        AppAccount fromAcc = tr != null ? accMap.get(tr.getFromAccountId()) : null;
        AppAccount toAcc = tr != null ? accMap.get(tr.getToAccountId()) : null;
        return new TransactionVO(
                tx.getId(), tx.getTransactionNo(), tx.getBookId(), tx.getUserId(),
                tx.getTransactionType(), tx.getCategoryId(),
                cat != null ? cat.getCategoryName() : null,
                cat != null ? cat.getIcon() : null,
                cat != null ? cat.getColor() : null,
                tx.getAccountId(),
                acc != null ? acc.getAccountName() : null,
                tr != null ? tr.getFromAccountId() : null,
                fromAcc != null ? fromAcc.getAccountName() : null,
                tr != null ? tr.getToAccountId() : null,
                toAcc != null ? toAcc.getAccountName() : null,
                tx.getAmount(), tx.getCurrencyCode(), tx.getTransactionDate(),
                tx.getMerchant(), tx.getRemark(), tx.getStatus(), tx.getCreatedAt()
        );
    }

    private AppCategory requireValidCategory(Long bookId, Long categoryId, TransactionType txType) {
        AppCategory cat = categoryMapper.selectById(categoryId);
        if (cat == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "分类不存在");
        }
        if (!cat.getBookId().equals(bookId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权使用其他账本的分类");
        }
        if (!Integer.valueOf(1).equals(cat.getStatus())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "该分类已停用");
        }
        if (!cat.getCategoryType().equals(txType.name())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "分类类型与交易类型不匹配");
        }
        return cat;
    }

    private AppAccount requireActiveAccountInBook(AppAccount account, Long bookId) {
        if (account == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "账户不存在");
        }
        if (!account.getBookId().equals(bookId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权使用其他账本的账户");
        }
        if (!Integer.valueOf(1).equals(account.getStatus())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "账户已停用");
        }
        return account;
    }

    private AppTransfer findTransferByTxId(Long txId) {
        return transferMapper.selectOne(new LambdaQueryWrapper<AppTransfer>()
                .eq(AppTransfer::getTransactionId, txId));
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String t = value.trim();
        return t.isEmpty() ? null : t;
    }

    private String serializeResponse(ApiResponse<TransactionVO> response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "响应序列化失败");
        }
    }
}
