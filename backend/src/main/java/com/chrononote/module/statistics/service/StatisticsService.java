package com.chrononote.module.statistics.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.enums.MemberRole;
import com.chrononote.common.enums.TransactionStatus;
import com.chrononote.common.enums.TransactionType;
import com.chrononote.common.exception.BusinessException;
import com.chrononote.common.util.MoneyUtils;
import com.chrononote.module.category.entity.AppCategory;
import com.chrononote.module.category.mapper.AppCategoryMapper;
import com.chrononote.module.statistics.vo.*;
import com.chrononote.module.transaction.entity.AppTransaction;
import com.chrononote.module.transaction.mapper.AppTransactionMapper;
import com.chrononote.security.BookAuthorizationService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class StatisticsService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final AppTransactionMapper transactionMapper;
    private final AppCategoryMapper categoryMapper;
    private final BookAuthorizationService authService;

    public StatisticsService(
            AppTransactionMapper transactionMapper,
            AppCategoryMapper categoryMapper,
            BookAuthorizationService authService) {
        this.transactionMapper = transactionMapper;
        this.categoryMapper = categoryMapper;
        this.authService = authService;
    }

    public OverviewStatsVO overview(Long userId, Long bookId, LocalDate startDate, LocalDate endDate) {
        authService.requireBookAccess(userId, bookId, MemberRole.OWNER);
        validateRange(startDate, endDate);
        List<AppTransaction> rows = fetchActiveInRange(bookId, startDate, endDate, null);

        BigDecimal income = MoneyUtils.zero();
        BigDecimal expense = MoneyUtils.zero();
        long count = 0;
        for (AppTransaction tx : rows) {
            if (TransactionType.INCOME.name().equals(tx.getTransactionType())) {
                income = MoneyUtils.scale(income.add(MoneyUtils.scale(tx.getAmount())));
                count++;
            } else if (TransactionType.EXPENSE.name().equals(tx.getTransactionType())) {
                expense = MoneyUtils.scale(expense.add(MoneyUtils.scale(tx.getAmount())));
                count++;
            }
        }
        BigDecimal balance = MoneyUtils.scale(income.subtract(expense));
        BigDecimal savingsRate = income.compareTo(BigDecimal.ZERO) > 0
                ? balance.multiply(HUNDRED).divide(income, 2, RoundingMode.HALF_UP)
                : null;
        return new OverviewStatsVO(income, expense, balance, savingsRate, count);
    }

    public CategoryStatsVO categoryBreakdown(Long userId, Long bookId, LocalDate startDate, LocalDate endDate, String type) {
        authService.requireBookAccess(userId, bookId, MemberRole.OWNER);
        validateRange(startDate, endDate);
        String normalizedType = type == null ? "" : type.trim().toUpperCase();
        if (!TransactionType.EXPENSE.name().equals(normalizedType) && !TransactionType.INCOME.name().equals(normalizedType)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "统计类型必须为EXPENSE或INCOME");
        }

        List<AppTransaction> rows = fetchActiveInRange(bookId, startDate, endDate, normalizedType);
        Map<Long, AppCategory> catMap = categoryMapper.selectList(new LambdaQueryWrapper<AppCategory>()
                        .eq(AppCategory::getBookId, bookId))
                .stream().collect(Collectors.toMap(AppCategory::getId, c -> c));

        Map<Long, BigDecimal> amountByRoot = new HashMap<>();
        Map<Long, Long> countByRoot = new HashMap<>();
        BigDecimal total = MoneyUtils.zero();
        for (AppTransaction tx : rows) {
            if (tx.getCategoryId() == null) {
                continue;
            }
            AppCategory cat = catMap.get(tx.getCategoryId());
            if (cat == null) {
                continue;
            }
            long rootId = (cat.getParentId() != null && cat.getParentId() > 0L) ? cat.getParentId() : cat.getId();
            AppCategory root = catMap.get(rootId);
            if (root == null) {
                continue;
            }
            BigDecimal amt = MoneyUtils.scale(tx.getAmount());
            amountByRoot.merge(rootId, amt, (a, b) -> MoneyUtils.scale(a.add(b)));
            countByRoot.merge(rootId, 1L, Long::sum);
            total = MoneyUtils.scale(total.add(amt));
        }

        List<CategoryStatItemVO> items = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : amountByRoot.entrySet()) {
            AppCategory root = catMap.get(entry.getKey());
            BigDecimal pct = total.compareTo(BigDecimal.ZERO) > 0
                    ? entry.getValue().multiply(HUNDRED).divide(total, 2, RoundingMode.HALF_UP)
                    : MoneyUtils.zero();
            items.add(new CategoryStatItemVO(
                    root.getId(), root.getCategoryName(), root.getIcon(), root.getColor(),
                    entry.getValue(), pct, countByRoot.getOrDefault(entry.getKey(), 0L)));
        }
        items.sort(Comparator.comparing(CategoryStatItemVO::amount).reversed()
                .thenComparing(CategoryStatItemVO::categoryId));
        return new CategoryStatsVO(total, items);
    }

    public TrendStatsVO trend(Long userId, Long bookId, LocalDate startDate, LocalDate endDate, String granularity) {
        authService.requireBookAccess(userId, bookId, MemberRole.OWNER);
        validateRange(startDate, endDate);
        String gran = (granularity == null || granularity.isBlank()) ? "DAY" : granularity.trim().toUpperCase();
        if (!"DAY".equals(gran) && !"MONTH".equals(gran)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "粒度必须为DAY或MONTH");
        }

        Map<String, BigDecimal> incomeMap = new LinkedHashMap<>();
        Map<String, BigDecimal> expenseMap = new LinkedHashMap<>();
        if ("DAY".equals(gran)) {
            if (ChronoUnit.DAYS.between(startDate, endDate) > 366) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "按日趋势跨度不能超过366天");
            }
            LocalDate cursor = startDate;
            while (!cursor.isAfter(endDate)) {
                String label = cursor.toString();
                incomeMap.put(label, MoneyUtils.zero());
                expenseMap.put(label, MoneyUtils.zero());
                cursor = cursor.plusDays(1);
            }
        } else {
            if (ChronoUnit.MONTHS.between(YearMonth.from(startDate), YearMonth.from(endDate)) > 60) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "按月趋势跨度不能超过60个月");
            }
            YearMonth cursor = YearMonth.from(startDate);
            YearMonth last = YearMonth.from(endDate);
            while (!cursor.isAfter(last)) {
                String label = cursor.format(MONTH_FMT);
                incomeMap.put(label, MoneyUtils.zero());
                expenseMap.put(label, MoneyUtils.zero());
                cursor = cursor.plusMonths(1);
            }
        }

        List<AppTransaction> rows = fetchActiveInRange(bookId, startDate, endDate, null);
        for (AppTransaction tx : rows) {
            String label = "DAY".equals(gran)
                    ? tx.getTransactionDate().toLocalDate().toString()
                    : YearMonth.from(tx.getTransactionDate()).format(MONTH_FMT);
            if (!incomeMap.containsKey(label)) {
                continue;
            }
            BigDecimal amt = MoneyUtils.scale(tx.getAmount());
            if (TransactionType.INCOME.name().equals(tx.getTransactionType())) {
                incomeMap.put(label, MoneyUtils.scale(incomeMap.get(label).add(amt)));
            } else if (TransactionType.EXPENSE.name().equals(tx.getTransactionType())) {
                expenseMap.put(label, MoneyUtils.scale(expenseMap.get(label).add(amt)));
            }
        }

        List<TrendPointVO> points = new ArrayList<>();
        for (String label : incomeMap.keySet()) {
            BigDecimal inc = incomeMap.get(label);
            BigDecimal exp = expenseMap.get(label);
            points.add(new TrendPointVO(label, inc, exp, MoneyUtils.scale(inc.subtract(exp))));
        }
        return new TrendStatsVO(gran, points);
    }

    private List<AppTransaction> fetchActiveInRange(Long bookId, LocalDate startDate, LocalDate endDate, String type) {
        LambdaQueryWrapper<AppTransaction> wrapper = new LambdaQueryWrapper<AppTransaction>()
                .eq(AppTransaction::getBookId, bookId)
                .eq(AppTransaction::getStatus, TransactionStatus.ACTIVE.name())
                .ge(AppTransaction::getTransactionDate, startDate.atStartOfDay())
                .lt(AppTransaction::getTransactionDate, endDate.plusDays(1).atStartOfDay());
        if (type != null) {
            wrapper.eq(AppTransaction::getTransactionType, type);
        } else {
            wrapper.in(AppTransaction::getTransactionType, List.of(
                    TransactionType.EXPENSE.name(), TransactionType.INCOME.name()));
        }
        return transactionMapper.selectList(wrapper);
    }

    private void validateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "起止日期不能为空");
        }
        if (endDate.isBefore(startDate)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "结束日期不能早于开始日期");
        }
        if (endDate.equals(LocalDate.MAX)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "结束日期超出有效范围");
        }
    }
}
