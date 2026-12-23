package com.chrononote.module.account;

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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountAndLedgerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    private String tokenA;
    private String tokenB;
    private long bookA;

    @BeforeEach
    void setup() throws Exception {
        for (String table : new String[]{
                "app_idempotency_key", "app_operation_log", "app_account_ledger",
                "app_sms_code", "app_user_oauth", "app_refresh_token",
                "app_category", "app_account", "app_book_member", "app_book", "app_user"}) {
            jdbcTemplate.execute("DELETE FROM " + table);
        }
        tokenA = registerAndGetToken("acca", "Pass1234");
        tokenB = registerAndGetToken("accb", "Pass1234");
        String booksJson = mockMvc.perform(get("/api/books").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        bookA = objectMapper.readTree(booksJson).get("data").get(0).get("id").asLong();
    }

    private String registerAndGetToken(String username, String password) throws Exception {
        String res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(res).get("data").get("accessToken").asText();
    }

    @Test
    void openingBalancesCreateExpectedLedgersAndReconcileCleanly() throws Exception {
        String posRes = mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookA + ",\"accountName\":\"招行卡\",\"accountType\":\"BANK\",\"initialBalance\":1000.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentBalance").value("1000.00"))
                .andReturn().getResponse().getContentAsString();
        long posId = objectMapper.readTree(posRes).get("data").get("id").asLong();

        mockMvc.perform(get("/api/accounts/" + posId + "/ledger").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].ledgerType").value("OPENING"))
                .andExpect(jsonPath("$.data.records[0].direction").value("IN"))
                .andExpect(jsonPath("$.data.records[0].amount").value("1000.00"))
                .andExpect(jsonPath("$.data.records[0].balanceBefore").value("0.00"))
                .andExpect(jsonPath("$.data.records[0].balanceAfter").value("1000.00"));

        mockMvc.perform(get("/api/accounts/" + posId + "/reconcile").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.consistent").value(true))
                .andExpect(jsonPath("$.data.diff").value("0.00"));

        String negRes = mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookA + ",\"accountName\":\"信用卡\",\"accountType\":\"CREDIT_CARD\",\"initialBalance\":-200.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentBalance").value("-200.00"))
                .andReturn().getResponse().getContentAsString();
        long negId = objectMapper.readTree(negRes).get("data").get("id").asLong();

        mockMvc.perform(get("/api/accounts/" + negId + "/ledger").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].ledgerType").value("OPENING"))
                .andExpect(jsonPath("$.data.records[0].direction").value("OUT"))
                .andExpect(jsonPath("$.data.records[0].amount").value("200.00"))
                .andExpect(jsonPath("$.data.records[0].balanceAfter").value("-200.00"));

        String zeroRes = mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookA + ",\"accountName\":\"零钱\",\"accountType\":\"CASH\",\"initialBalance\":0.00}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long zeroId = objectMapper.readTree(zeroRes).get("data").get("id").asLong();
        mockMvc.perform(get("/api/accounts/" + zeroId + "/ledger").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void adjustBalanceIsIdempotentWritesAuditAndUpdateCannotOverwriteBalance() throws Exception {
        String accRes = mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookA + ",\"accountName\":\"现金盘点\",\"accountType\":\"CASH\",\"initialBalance\":1000.00}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long accId = objectMapper.readTree(accRes).get("data").get("id").asLong();

        // PUT cannot mutate balance
        mockMvc.perform(put("/api/accounts/" + accId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountName\":\"现金盘点2\",\"currentBalance\":99999.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountName").value("现金盘点2"))
                .andExpect(jsonPath("$.data.currentBalance").value("1000.00"));

        // Adjust balance with Idempotency-Key
        String adj1 = mockMvc.perform(post("/api/accounts/" + accId + "/adjust")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", "adj-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actualBalance\":850.00,\"reason\":\"盘点差异\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentBalance").value("850.00"))
                .andReturn().getResponse().getContentAsString();

        String adj2 = mockMvc.perform(post("/api/accounts/" + accId + "/adjust")
                        .header("Authorization", "Bearer " + tokenA)
                        .header("Idempotency-Key", "adj-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actualBalance\":850.00,\"reason\":\"盘点差异\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals(adj1, adj2);

        String ledgers = mockMvc.perform(get("/api/accounts/" + accId + "/ledger").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode recs = objectMapper.readTree(ledgers).get("data").get("records");
        assertEquals(2, recs.size());
        assertEquals("ADJUSTMENT", recs.get(0).get("ledgerType").asText());
        assertEquals("OUT", recs.get(0).get("direction").asText());
        assertEquals("150.00", recs.get(0).get("amount").asText());

        Integer logCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM app_operation_log WHERE target_type = 'ACCOUNT' AND target_id = ? AND action = 'ADJUST_BALANCE'",
                Integer.class, accId);
        assertEquals(1, logCount);

        mockMvc.perform(get("/api/accounts/" + accId + "/reconcile").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.consistent").value(true));

        // Cross-user IDOR blocked
        mockMvc.perform(get("/api/accounts/" + accId + "/ledger").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/accounts/" + accId + "/adjust")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actualBalance\":0.00,\"reason\":\"越权\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/accounts/" + accId + "/reconcile").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());
    }
}
