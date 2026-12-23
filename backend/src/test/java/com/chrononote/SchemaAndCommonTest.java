package com.chrononote;

import com.chrononote.common.exception.BusinessException;
import com.chrononote.common.util.HashUtils;
import com.chrononote.common.util.MoneyUtils;
import com.chrononote.common.util.TransactionNoGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class SchemaAndCommonTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayCreatesAll13MvpTables() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT LOWER(TABLE_NAME) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'public'",
                String.class
        );
        List<String> expected = List.of(
                "app_user", "app_refresh_token", "app_book", "app_book_member",
                "app_account", "app_category", "app_transaction", "app_transfer",
                "app_account_ledger", "app_operation_log", "app_idempotency_key",
                "app_user_oauth", "app_sms_code"
        );
        for (String name : expected) {
            assertTrue(tables.contains(name), "Missing table: " + name);
        }
    }

    @Test
    void moneyUtilsEnforcesScaleAndPositiveValidation() {
        assertEquals(new BigDecimal("12.35"), MoneyUtils.scale(new BigDecimal("12.345")));
        assertEquals(new BigDecimal("0.00"), MoneyUtils.zero());
        assertEquals(new BigDecimal("100.50"), MoneyUtils.requirePositive(new BigDecimal("100.5"), "amount"));
        assertThrows(BusinessException.class, () -> MoneyUtils.requirePositive(BigDecimal.ZERO, "amount"));
        assertThrows(BusinessException.class, () -> MoneyUtils.requirePositive(new BigDecimal("-1.00"), "amount"));
    }

    @Test
    void hashAndTransactionNoGeneratorProduceValidOutputs() {
        String h1 = HashUtils.sha256("123456");
        assertEquals(64, h1.length());
        assertEquals(h1, HashUtils.sha256("123456"));
        Set<String> nos = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            String no = TransactionNoGenerator.next();
            assertTrue(no.startsWith("TX"));
            assertTrue(nos.add(no), "Duplicate tx no: " + no);
        }
    }
}
