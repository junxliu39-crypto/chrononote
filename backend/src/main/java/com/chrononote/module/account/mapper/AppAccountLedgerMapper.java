package com.chrononote.module.account.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.chrononote.module.account.entity.AppAccountLedger;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface AppAccountLedgerMapper extends BaseMapper<AppAccountLedger> {

    @Select("SELECT COALESCE(SUM(CASE WHEN direction = 'IN' THEN amount ELSE -amount END), 0) " +
            "FROM app_account_ledger WHERE account_id = #{accountId}")
    BigDecimal sumNetBalanceByAccountId(@Param("accountId") Long accountId);

    @Select("SELECT account_id AS \"accountId\", " +
            "SUM(CASE WHEN direction = 'IN' THEN amount ELSE -amount END) AS \"netAmount\" " +
            "FROM app_account_ledger WHERE transaction_id = #{transactionId} GROUP BY account_id")
    List<Map<String, Object>> sumNetByTransactionIdGroupedByAccount(@Param("transactionId") Long transactionId);
}
