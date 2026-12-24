package com.chrononote.module.statistics;

import com.alibaba.excel.EasyExcel;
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

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StatisticsAndExportIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    private String tokenA;
    private String tokenB;
    private long bookA;
    private long cashId;
    private long bankId;
    private long breakfastId; // level-2 under 餐饮
    private long transportId; // level-1 交通
    private long salaryId;    // level-1 工资

    @BeforeEach
    void setup() throws Exception {
        for (String table : new String[]{
                "app_transfer", "app_transaction", "app_idempotency_key", "app_operation_log",
                "app_account_ledger", "app_sms_code", "app_user_oauth", "app_refresh_token",
                "app_category", "app_account", "app_book_member", "app_book", "app_user"}) {
            jdbcTemplate.execute("DELETE FROM " + table);
        }
        tokenA = registerAndGetToken("stata", "Pass1234");
        tokenB = registerAndGetToken("statb", "Pass1234");
        String booksJson = mockMvc.perform(get("/api/books").header("Authorization", "Bearer " + tokenA))
                .andReturn().getResponse().getContentAsString();
        bookA = objectMapper.readTree(booksJson).get("data").get(0).get("id").asLong();

        String accJson = mockMvc.perform(get("/api/accounts").header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA)))
                .andReturn().getResponse().getContentAsString();
        JsonNode accs = objectMapper.readTree(accJson).get("data").get("accounts");
        cashId = accs.get(0).get("id").asLong();
        bankId = accs.get(3).get("id").asLong();

        String expJson = mockMvc.perform(get("/api/categories").header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA)).param("type", "EXPENSE"))
                .andReturn().getResponse().getContentAsString();
        JsonNode expArr = objectMapper.readTree(expJson).get("data");
        breakfastId = expArr.get(0).get("children").get(0).get("id").asLong(); // 餐饮 -> 早餐
        transportId = expArr.get(2).get("id").asLong(); // 交通

        String incJson = mockMvc.perform(get("/api/categories").header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA)).param("type", "INCOME"))
                .andReturn().getResponse().getContentAsString();
        salaryId = objectMapper.readTree(incJson).get("data").get(0).get("id").asLong();

        // Seed data for 2026-12: income 10000, breakfast 120 (remark with formula injection), transport 80, transfer 2000, deleted expense 500, adjustment 300
        createTx(tokenA, bookA, "INCOME", salaryId, bankId, "10000.00", "2026-12-01 09:00:00", "发薪");
        createTx(tokenA, bookA, "EXPENSE", breakfastId, cashId, "120.00", "2026-12-02 08:00:00", "=SUM(A1)");
        createTx(tokenA, bookA, "EXPENSE", transportId, cashId, "80.00", "2026-12-03 08:00:00", "地铁");
        mockMvc.perform(post("/api/transactions/transfer").header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookA + ",\"fromAccountId\":" + bankId + ",\"toAccountId\":" + cashId
                                + ",\"amount\":2000.00,\"transactionDate\":\"2026-12-04 10:00:00\",\"remark\":\"转账\"}"))
                .andExpect(status().isOk());
        long deletedId = createTx(tokenA, bookA, "EXPENSE", transportId, cashId, "500.00", "2026-12-05 10:00:00", "已删除");
        mockMvc.perform(delete("/api/transactions/" + deletedId).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/accounts/" + cashId + "/adjust").header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actualBalance\":2100.00,\"reason\":\"盘点\"}"))
                .andExpect(status().isOk());
    }

    private String registerAndGetToken(String username, String password) throws Exception {
        String res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(res).get("data").get("accessToken").asText();
    }

    private long createTx(String token, long bookId, String type, long catId, long accId,
                          String amount, String date, String remark) throws Exception {
        String res = mockMvc.perform(post("/api/transactions").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookId + ",\"transactionType\":\"" + type + "\",\"categoryId\":" + catId
                                + ",\"accountId\":" + accId + ",\"amount\":" + amount + ",\"transactionDate\":\"" + date
                                + "\",\"remark\":\"" + remark + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(res).get("data").get("id").asLong();
    }

    @Test
    void overviewCategoryRollupAndTrendComputeExactMetrics() throws Exception {
        mockMvc.perform(get("/api/statistics/overview").header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA))
                        .param("startDate", "2026-12-01").param("endDate", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalIncome").value("10000.00"))
                .andExpect(jsonPath("$.data.totalExpense").value("200.00"))
                .andExpect(jsonPath("$.data.balance").value("9800.00"))
                .andExpect(jsonPath("$.data.savingsRate").value("98.00"))
                .andExpect(jsonPath("$.data.transactionCount").value(3));

        // Zero income month -> savingsRate is null
        mockMvc.perform(get("/api/statistics/overview").header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA))
                        .param("startDate", "2026-11-01").param("endDate", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.savingsRate").doesNotExist());

        // Category rollup: 早餐 rolls into 餐饮 (120.00, 60.00%) ahead of 交通 (80.00, 40.00%)
        mockMvc.perform(get("/api/statistics/category").header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA))
                        .param("startDate", "2026-12-01").param("endDate", "2026-12-31")
                        .param("type", "EXPENSE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value("200.00"))
                .andExpect(jsonPath("$.data.items[0].categoryName").value("餐饮"))
                .andExpect(jsonPath("$.data.items[0].amount").value("120.00"))
                .andExpect(jsonPath("$.data.items[0].percentage").value("60.00"))
                .andExpect(jsonPath("$.data.items[1].categoryName").value("交通"))
                .andExpect(jsonPath("$.data.items[1].amount").value("80.00"))
                .andExpect(jsonPath("$.data.items[1].percentage").value("40.00"));

        // Trend DAY & MONTH
        mockMvc.perform(get("/api/statistics/trend").header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA))
                        .param("startDate", "2026-12-01").param("endDate", "2026-12-03")
                        .param("granularity", "DAY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.points.length()").value(3))
                .andExpect(jsonPath("$.data.points[0].income").value("10000.00"))
                .andExpect(jsonPath("$.data.points[1].expense").value("120.00"));

        mockMvc.perform(get("/api/statistics/trend").header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA))
                        .param("startDate", "2026-11-01").param("endDate", "2026-12-31")
                        .param("granularity", "MONTH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.points.length()").value(2))
                .andExpect(jsonPath("$.data.points[1].balance").value("9800.00"));
    }

    @Test
    void csvAndXlsxExportsWorkAndBlockIdor() throws Exception {
        byte[] csvBytes = mockMvc.perform(get("/api/export/transactions")
                        .header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA))
                        .param("format", "csv"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(csvBytes.length > 3);
        assertEquals((byte) 0xEF, csvBytes[0]);
        assertEquals((byte) 0xBB, csvBytes[1]);
        assertEquals((byte) 0xBF, csvBytes[2]);
        String csvText = new String(csvBytes, 3, csvBytes.length - 3, StandardCharsets.UTF_8);
        assertTrue(csvText.contains("交易编号"));
        assertTrue(csvText.contains("'=SUM(A1)"));

        byte[] xlsxBytes = mockMvc.perform(get("/api/export/transactions")
                        .header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA))
                        .param("format", "xlsx"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andReturn().getResponse().getContentAsByteArray();
        List<Map<Integer, String>> rows = EasyExcel.read(new ByteArrayInputStream(xlsxBytes))
                .sheet().doReadSync();
        assertEquals(4, rows.size()); // income + 2 expenses + 1 transfer (deleted excluded)
        List<String> amounts = rows.stream().map(r -> r.get(3)).toList();
        assertTrue(amounts.contains("10000.00"));
        assertTrue(amounts.contains("120.00"));
        assertTrue(amounts.contains("80.00"));
        assertTrue(amounts.contains("2000.00"));

        // IDOR 403
        mockMvc.perform(get("/api/statistics/overview").header("Authorization", "Bearer " + tokenB)
                        .param("bookId", String.valueOf(bookA))
                        .param("startDate", "2026-12-01").param("endDate", "2026-12-31"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/statistics/category").header("Authorization", "Bearer " + tokenB)
                        .param("bookId", String.valueOf(bookA))
                        .param("startDate", "2026-12-01").param("endDate", "2026-12-31")
                        .param("type", "EXPENSE"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/statistics/trend").header("Authorization", "Bearer " + tokenB)
                        .param("bookId", String.valueOf(bookA))
                        .param("startDate", "2026-12-01").param("endDate", "2026-12-31")
                        .param("granularity", "DAY"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/export/transactions").header("Authorization", "Bearer " + tokenB)
                        .param("bookId", String.valueOf(bookA)).param("format", "csv"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/export/transactions").header("Authorization", "Bearer " + tokenB)
                        .param("bookId", String.valueOf(bookA)).param("format", "xlsx"))
                .andExpect(status().isForbidden());
    }
}
