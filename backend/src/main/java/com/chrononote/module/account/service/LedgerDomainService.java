package com.chrononote.module.account.service;

import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.enums.LedgerDirection;
import com.chrononote.common.enums.LedgerType;
import com.chrononote.common.exception.BusinessException;
import com.chrononote.common.util.MoneyUtils;
import com.chrononote.module.account.entity.AppAccount;
import com.chrononote.module.account.entity.AppAccountLedger;
import com.chrononote.module.account.mapper.AppAccountLedgerMapper;
import com.chrononote.module.account.mapper.AppAccountMapper;
import com.chrononote.module.account.vo.ReconcileResultVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

/**
 * Single authoritative gatekeeper for all account balance mutations and append-only ledger writes.
 * Invariant: app_account.current_balance == SUM(IN) - SUM(OUT) in app_account_ledger.
 */
@Service
public class LedgerDomainService {

    private final AppAccountMapper accountMapper;
    private final AppAccountLedgerMapper ledgerMapper;

    public LedgerDomainService(AppAccountMapper accountMapper, AppAccountLedgerMapper ledgerMapper) {
        this.accountMapper = accountMapper;
        this.ledgerMapper = ledgerMapper;
    }

    /**
     * Locks unique accounts strictly in ascending ID order to prevent deadlocks under concurrent transfers/edits.
     */
    public Map<Long, AppAccount> lockAccountsAscending(Collection<Long> accountIds) {
        List<Long> sortedIds = accountIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        Map<Long, AppAccount> locked = new LinkedHashMap<>();
        for (Long id : sortedIds) {
            AppAccount account = accountMapper.selectByIdForUpdate(id);
            if (account == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "账户不存在: " + id);
            }
            locked.put(id, account);
        }
        return locked;
    }

    public AppAccountLedger postLedger(AppAccount lockedAccount,
                                       Long transactionId,
                                       LedgerType type,
                                       LedgerDirection direction,
                                       BigDecimal positiveAmount,
                                       String remark) {
        BigDecimal amount = MoneyUtils.requirePositive(positiveAmount, "流水金额");
        BigDecimal before = MoneyUtils.scale(lockedAccount.getCurrentBalance());
        BigDecimal after = direction == LedgerDirection.IN
                ? MoneyUtils.scale(before.add(amount))
                : MoneyUtils.scale(before.subtract(amount));

        AppAccountLedger ledger = new AppAccountLedger();
        ledger.setBookId(lockedAccount.getBookId());
        ledger.setAccountId(lockedAccount.getId());
        ledger.setTransactionId(transactionId);
        ledger.setLedgerType(type.name());
        ledger.setDirection(direction.name());
        ledger.setAmount(amount);
        ledger.setCurrencyCode(lockedAccount.getCurrencyCode());
        ledger.setBalanceBefore(before);
        ledger.setBalanceAfter(after);
        ledger.setRemark(remark);
        ledgerMapper.insert(ledger);

        lockedAccount.setCurrentBalance(after);
        lockedAccount.setVersion((lockedAccount.getVersion() == null ? 0 : lockedAccount.getVersion()) + 1);
        accountMapper.updateById(lockedAccount);
        return ledger;
    }

    /**
     * Aggregates the net IN - OUT effect per account for the given transaction and appends
     * exact opposite REVERSAL ledger entries so repeated edits never double-reverse.
     */
    public void reverseTransactionLedgers(Long bookId,
                                          Long transactionId,
                                          Map<Long, AppAccount> lockedAccountsById,
                                          String remark) {
        List<Map<String, Object>> netRows = ledgerMapper.sumNetByTransactionIdGroupedByAccount(transactionId);
        for (Map<String, Object> row : netRows) {
            Long accountId = ((Number) row.get("accountId")).longValue();
            BigDecimal net = MoneyUtils.scale(new BigDecimal(row.get("netAmount").toString()));
            if (net.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            AppAccount account = lockedAccountsById.get(accountId);
            if (account == null || !account.getBookId().equals(bookId)) {
                throw new BusinessException(ErrorCode.CONFLICT, "冲正账户未锁定或账本不匹配");
            }
            if (net.compareTo(BigDecimal.ZERO) > 0) {
                postLedger(account, transactionId, LedgerType.REVERSAL, LedgerDirection.OUT, net, remark);
            } else {
                postLedger(account, transactionId, LedgerType.REVERSAL, LedgerDirection.IN, net.abs(), remark);
            }
        }
    }

    @Transactional(readOnly = true)
    public ReconcileResultVO reconcileAccount(Long bookId, Long accountId) {
        AppAccount account = accountMapper.selectById(accountId);
        if (account == null || !account.getBookId().equals(bookId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "账户不存在");
        }
        BigDecimal snapshot = MoneyUtils.scale(account.getCurrentBalance());
        BigDecimal calculated = MoneyUtils.scale(ledgerMapper.sumNetBalanceByAccountId(accountId));
        BigDecimal diff = MoneyUtils.scale(snapshot.subtract(calculated));
        return new ReconcileResultVO(
                account.getId(),
                account.getAccountName(),
                snapshot,
                calculated,
                diff,
                diff.compareTo(BigDecimal.ZERO) == 0
        );
    }
}
