package com.chrononote.module.transaction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TransactionAccountingIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    private String tokenA;
    private String tokenB;
    private long bookA;
    private long cashId;
    private long bankId;
    private long expCatId;
    private long incCatId;

    @BeforeEach
    void setup() throws Exception {
        for (String table : new String[]{
                "app_transfer", "app_transaction", "app_idempotency_key", "app_operation_log",
                "app_account_ledger", "app_sms_code", "app_user_oauth", "app_refresh_token",
                "app_category", "app_account", "app_book_member", "app_book", "app_user"}) {
            jdbcTemplate.execute("DELETE FROM " + table);
        }
        tokenA = registerAndGetToken("txa", "Pass1234");
        tokenB = registerAndGetToken("txb", "Pass1234");
        String booksJson = mockMvc.perform(get("/api/books").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        bookA = objectMapper.readTree(booksJson).get("data").get(0).get("id").asLong();

        cashId = createAccount(tokenA, bookA, "测试现金", "CASH", "1000.00");
        bankId = createAccount(tokenA, bookA, "测试银行卡", "BANK", "5000.00");

        String expCats = mockMvc.perform(get("/api/categories").header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA)).param("type", "EXPENSE"))
                .andReturn().getResponse().getContentAsString();
        expCatId = objectMapper.readTree(expCats).get("data").get(0).get("id").asLong();

        String incCats = mockMvc.perform(get("/api/categories").header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA)).param("type", "INCOME"))
                .andReturn().getResponse().getContentAsString();
        incCatId = objectMapper.readTree(incCats).get("data").get(0).get("id").asLong();
    }

    private String registerAndGetToken(String username, String password) throws Exception {
        String res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(res).get("data").get("accessToken").asText();
    }

    private long createAccount(String token, long bookId, String name, String type, String initial) throws Exception {
        String res = mockMvc.perform(post("/api/accounts").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookId + ",\"accountName\":\"" + name + "\",\"accountType\":\"" + type + "\",\"initialBalance\":" + initial + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(res).get("data").get("id").asLong();
    }

    private String balanceOf(String token, long accountId) throws Exception {
        String res = mockMvc.perform(get("/api/accounts/" + accountId + "/reconcile").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.consistent").value(true))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(res).get("data").get("snapshotBalance").asText();
    }

    @Test
    void expenseTransferCrossAccountEditDeleteReverseAndNegativeBalance() throws Exception {
        // 1. Expense: Cash 1000 -> 900
        String expRes = mockMvc.perform(post("/api/transactions")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookA + ",\"transactionType\":\"EXPENSE\",\"categoryId\":" + expCatId
                                + ",\"accountId\":" + cashId + ",\"amount\":100.00,\"transactionDate\":\"2026-12-10 12:00:00\",\"merchant\":\"面馆\",\"remark\":\"午饭\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.amount").value("100.00"))
                .andReturn().getResponse().getContentAsString();
        long expId = objectMapper.readTree(expRes).get("data").get("id").asLong();
        assertEquals("900.00", balanceOf(tokenA, cashId));

        // 2. Transfer: Bank 5000 -> Cash 500 => Bank 4500, Cash 1400
        String trRes = mockMvc.perform(post("/api/transactions/transfer")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookA + ",\"fromAccountId\":" + bankId + ",\"toAccountId\":" + cashId
                                + ",\"amount\":500.00,\"transactionDate\":\"2026-12-11 09:00:00\",\"remark\":\"取现\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.transactionType").value("TRANSFER"))
                .andReturn().getResponse().getContentAsString();
        long trId = objectMapper.readTree(trRes).get("data").get("id").asLong();
        assertEquals("4500.00", balanceOf(tokenA, bankId));
        assertEquals("1400.00", balanceOf(tokenA, cashId));

        // Same-account transfer rejected
        mockMvc.perform(post("/api/transactions/transfer")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookA + ",\"fromAccountId\":" + bankId + ",\"toAccountId\":" + bankId
                                + ",\"amount\":100.00,\"transactionDate\":\"2026-12-11 09:30:00\"}"))
                .andExpect(status().isBadRequest());

        // 3. Cross-account edit: Cash 100 -> Bank 200 => Cash 1500, Bank 4300
        mockMvc.perform(put("/api/transactions/" + expId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionType\":\"EXPENSE\",\"categoryId\":" + expCatId + ",\"accountId\":" + bankId
                                + ",\"amount\":200.00,\"transactionDate\":\"2026-12-10 12:00:00\",\"remark\":\"改为银行卡\"}"))
                .andExpect(status().isOk());
        assertEquals("1500.00", balanceOf(tokenA, cashId));
        assertEquals("4300.00", balanceOf(tokenA, bankId));

        // Edit again (verify no double-reversal): Bank 200 -> Bank 150 => Bank 4350
        mockMvc.perform(put("/api/transactions/" + expId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionType\":\"EXPENSE\",\"categoryId\":" + expCatId + ",\"accountId\":" + bankId
                                + ",\"amount\":150.00,\"transactionDate\":\"2026-12-10 12:00:00\",\"remark\":\"再次修改\"}"))
                .andExpect(status().isOk());
        assertEquals("4350.00", balanceOf(tokenA, bankId));

        // Detail includes audit logs
        mockMvc.perform(get("/api/transactions/" + expId).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.operationLogs.length()").value(2))
                .andExpect(jsonPath("$.data.operationLogs[0].action").value("UPDATE"))
                .andExpect(jsonPath("$.data.operationLogs[0].beforeSnapshot").isNotEmpty())
                .andExpect(jsonPath("$.data.operationLogs[0].afterSnapshot").isNotEmpty());

        Integer reversalCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM app_account_ledger WHERE transaction_id = ? AND ledger_type = 'REVERSAL'",
                Integer.class, expId);
        assertEquals(2, reversalCount);

        // Clearing merchant & remark to empty persists as null
        mockMvc.perform(put("/api/transactions/" + expId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionType\":\"EXPENSE\",\"categoryId\":" + expCatId + ",\"accountId\":" + bankId
                                + ",\"amount\":150.00,\"transactionDate\":\"2026-12-10 12:00:00\",\"merchant\":\"\",\"remark\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.merchant").doesNotExist())
                .andExpect(jsonPath("$.data.remark").doesNotExist());

        // Transfer edit: swap amount 500 -> 600
        mockMvc.perform(put("/api/transactions/" + trId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionType\":\"TRANSFER\",\"fromAccountId\":" + bankId + ",\"toAccountId\":" + cashId
                                + ",\"amount\":600.00,\"transactionDate\":\"2026-12-11 09:00:00\",\"remark\":\"修改转账\"}"))
                .andExpect(status().isOk());
        assertEquals("4250.00", balanceOf(tokenA, bankId));
        assertEquals("1600.00", balanceOf(tokenA, cashId));

        // Switching TRANSFER -> EXPENSE and EXPENSE -> TRANSFER disallowed
        mockMvc.perform(put("/api/transactions/" + trId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionType\":\"EXPENSE\",\"categoryId\":" + expCatId + ",\"accountId\":" + bankId
                                + ",\"amount\":500.00,\"transactionDate\":\"2026-12-11 09:00:00\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/transactions/" + expId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionType\":\"TRANSFER\",\"fromAccountId\":" + bankId + ",\"toAccountId\":" + cashId
                                + ",\"amount\":150.00,\"transactionDate\":\"2026-12-10 12:00:00\"}"))
                .andExpect(status().isBadRequest());

        // 4. Delete expense -> Bank restored, DELETED/deleted=1 persisted, second delete -> 409
        mockMvc.perform(delete("/api/transactions/" + expId).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
        assertEquals("4400.00", balanceOf(tokenA, bankId));
        assertEquals("DELETED", jdbcTemplate.queryForObject("SELECT status FROM app_transaction WHERE id = ?", String.class, expId));
        assertEquals(1, jdbcTemplate.queryForObject("SELECT deleted FROM app_transaction WHERE id = ?", Integer.class, expId));
        mockMvc.perform(delete("/api/transactions/" + expId).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isConflict());

        // Reverse transfer -> Bank 5000, Cash 1000, REVERSED/deleted=0 persisted, second reverse -> 409
        mockMvc.perform(post("/api/transactions/" + trId + "/reverse").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
        assertEquals("5000.00", balanceOf(tokenA, bankId));
        assertEquals("1000.00", balanceOf(tokenA, cashId));
        assertEquals("REVERSED", jdbcTemplate.queryForObject("SELECT status FROM app_transaction WHERE id = ?", String.class, trId));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT deleted FROM app_transaction WHERE id = ?", Integer.class, trId));
        mockMvc.perform(post("/api/transactions/" + trId + "/reverse").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isConflict());

        // 5. Negative balance allowed
        long zeroAcc = createAccount(tokenA, bookA, "透支账户", "CASH", "0.00");
        mockMvc.perform(post("/api/transactions")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookA + ",\"transactionType\":\"EXPENSE\",\"categoryId\":" + expCatId
                                + ",\"accountId\":" + zeroAcc + ",\"amount\":500.00,\"transactionDate\":\"2026-12-12 10:00:00\"}"))
                .andExpect(status().isOk());
        assertEquals("-500.00", balanceOf(tokenA, zeroAcc));
    }

    @Test
    void idempotencyBillFilteringAndIdorGuardWork() throws Exception {
        String body = "{\"bookId\":" + bookA + ",\"transactionType\":\"INCOME\",\"categoryId\":" + incCatId
                + ",\"accountId\":" + cashId + ",\"amount\":300.00,\"transactionDate\":\"2026-12-15 10:00:00\",\"merchant\":\"公司\",\"remark\":\"奖金\"}";
        String r1 = mockMvc.perform(post("/api/transactions")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", "tx-idem-1")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String r2 = mockMvc.perform(post("/api/transactions")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", "tx-idem-1")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(r1, r2);
        long txId = objectMapper.readTree(r1).get("data").get("id").asLong();
        assertEquals("1300.00", balanceOf(tokenA, cashId));

        String trBody = "{\"bookId\":" + bookA + ",\"fromAccountId\":" + bankId + ",\"toAccountId\":" + cashId
                + ",\"amount\":100.00,\"transactionDate\":\"2026-12-16 10:00:00\",\"remark\":\"转入现金\"}";
        String t1 = mockMvc.perform(post("/api/transactions/transfer")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", "tr-idem-1")
                        .contentType(MediaType.APPLICATION_JSON).content(trBody))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String t2 = mockMvc.perform(post("/api/transactions/transfer")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", "tr-idem-1")
                        .contentType(MediaType.APPLICATION_JSON).content(trBody))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(t1, t2);
        assertEquals("1400.00", balanceOf(tokenA, cashId));
        assertEquals("4900.00", balanceOf(tokenA, bankId));

        // Filter by accountId includes transfer destination account
        String listJson = mockMvc.perform(get("/api/transactions").header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA))
                        .param("accountId", String.valueOf(cashId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode recs = objectMapper.readTree(listJson).get("data").get("records");
        assertEquals(2, recs.size());
        assertEquals("TRANSFER", recs.get(0).get("transactionType").asText());

        // Cross-user IDOR returns 403 across all endpoints
        mockMvc.perform(get("/api/transactions").header("Authorization", "Bearer " + tokenB)
                        .param("bookId", String.valueOf(bookA))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/transactions/" + txId).header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/transactions").header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/transactions/transfer").header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON).content(trBody)).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/transactions/" + txId).header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionType\":\"INCOME\",\"categoryId\":" + incCatId + ",\"accountId\":" + cashId
                                + ",\"amount\":1.00,\"transactionDate\":\"2026-12-15 10:00:00\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/transactions/" + txId).header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/transactions/" + txId + "/reverse").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }

    @Test
    void concurrentExpensesAndBidirectionalTransfersStayConsistentWithoutDeadlock() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<?>> futures = new ArrayList<>();
        // 20 expenses of 10.00 from cashId -> -200.00
        for (int i = 0; i < 20; i++) {
            futures.add(pool.submit(() -> {
                mockMvc.perform(post("/api/transactions")
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"bookId\":" + bookA + ",\"transactionType\":\"EXPENSE\",\"categoryId\":" + expCatId
                                        + ",\"accountId\":" + cashId + ",\"amount\":10.00,\"transactionDate\":\"2026-12-20 12:00:00\"}"))
                        .andExpect(status().isOk());
                return null;
            }));
        }
        // 10 transfers A->B (25.00) and 10 transfers B->A (25.00) => net transfer effect = 0
        for (int i = 0; i < 10; i++) {
            futures.add(pool.submit(() -> {
                mockMvc.perform(post("/api/transactions/transfer")
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"bookId\":" + bookA + ",\"fromAccountId\":" + cashId + ",\"toAccountId\":" + bankId
                                        + ",\"amount\":25.00,\"transactionDate\":\"2026-12-20 12:00:00\"}"))
                        .andExpect(status().isOk());
                return null;
            }));
            futures.add(pool.submit(() -> {
                mockMvc.perform(post("/api/transactions/transfer")
                                .header("Authorization", "Bearer " + tokenA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"bookId\":" + bookA + ",\"fromAccountId\":" + bankId + ",\"toAccountId\":" + cashId
                                        + ",\"amount\":25.00,\"transactionDate\":\"2026-12-20 12:00:00\"}"))
                        .andExpect(status().isOk());
                return null;
            }));
        }
        try {
            for (Future<?> f : futures) {
                f.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdown();
        }

        assertEquals(new BigDecimal("800.00"), new BigDecimal(balanceOf(tokenA, cashId)));
        assertEquals(new BigDecimal("5000.00"), new BigDecimal(balanceOf(tokenA, bankId)));
    }
}
