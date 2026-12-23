package com.chrononote.module.book;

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
class BookAndCategoryIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    private String tokenA;
    private String tokenB;
    private long bookA;

    @BeforeEach
    void setupUsers() throws Exception {
        for (String table : new String[]{
                "app_sms_code", "app_user_oauth", "app_refresh_token",
                "app_category", "app_account", "app_book_member", "app_book", "app_user"}) {
            jdbcTemplate.execute("DELETE FROM " + table);
        }
        tokenA = registerAndGetToken("usera", "Pass1234");
        tokenB = registerAndGetToken("userb", "Pass1234");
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
    void bootstrapCreatesDefaultBookAnd16CategoriesAndProtectsSoleDefaultBook() throws Exception {
        mockMvc.perform(get("/api/books").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].bookName").value("我的账本"))
                .andExpect(jsonPath("$.data[0].isDefault").value(1));

        String expJson = mockMvc.perform(get("/api/categories")
                        .header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA))
                        .param("type", "EXPENSE"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals(10, objectMapper.readTree(expJson).get("data").size());
        assertTrue(objectMapper.readTree(expJson).get("data").get(0).get("children").size() > 0);

        String incJson = mockMvc.perform(get("/api/categories")
                        .header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA))
                        .param("type", "INCOME"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals(6, objectMapper.readTree(incJson).get("data").size());

        // Cannot delete sole/default book
        mockMvc.perform(delete("/api/books/" + bookA).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isBadRequest());
    }

    @Test
    void bookCrudDefaultSwitchAndDeleteNonDefaultBook() throws Exception {
        String created = mockMvc.perform(post("/api/books")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookName\":\"旅行账本\",\"bookType\":\"TRAVEL\",\"description\":\"2026旅行\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bookName").value("旅行账本"))
                .andReturn().getResponse().getContentAsString();
        long travelBookId = objectMapper.readTree(created).get("data").get("id").asLong();

        mockMvc.perform(put("/api/books/" + travelBookId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookName\":\"年度旅行账本\",\"bookType\":\"TRAVEL\",\"description\":\"更新\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bookName").value("年度旅行账本"));

        mockMvc.perform(post("/api/books/" + travelBookId + "/default")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());

        // Now original book is non-default and can be soft deleted
        mockMvc.perform(delete("/api/books/" + bookA).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/books").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(travelBookId));
    }

    @Test
    void categoryCrudDisableNotDeleteAndIdorBlocked() throws Exception {
        String l1Res = mockMvc.perform(post("/api/categories")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookA + ",\"parentId\":0,\"categoryName\":\"宠物\",\"categoryType\":\"EXPENSE\",\"sortNo\":99}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long l1Id = objectMapper.readTree(l1Res).get("data").get("id").asLong();

        String l2Res = mockMvc.perform(post("/api/categories")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookA + ",\"parentId\":" + l1Id + ",\"categoryName\":\"猫粮\",\"categoryType\":\"EXPENSE\",\"sortNo\":1}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long l2Id = objectMapper.readTree(l2Res).get("data").get("id").asLong();

        // Enforce max 2 levels
        mockMvc.perform(post("/api/categories")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":" + bookA + ",\"parentId\":" + l2Id + ",\"categoryName\":\"三级\",\"categoryType\":\"EXPENSE\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/categories/" + l2Id)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryName\":\"进口猫粮\",\"sortNo\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.categoryName").value("进口猫粮"));

        mockMvc.perform(patch("/api/categories/" + l1Id + "/status")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(status().isOk());

        String activeJson = mockMvc.perform(get("/api/categories")
                        .header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA))
                        .param("type", "EXPENSE")
                        .param("includeDisabled", "false"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals(10, objectMapper.readTree(activeJson).get("data").size());

        String allJson = mockMvc.perform(get("/api/categories")
                        .header("Authorization", "Bearer " + tokenA)
                        .param("bookId", String.valueOf(bookA))
                        .param("type", "EXPENSE")
                        .param("includeDisabled", "true"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode allArr = objectMapper.readTree(allJson).get("data");
        assertEquals(11, allArr.size());

        // Cross-user IDOR must return 403
        mockMvc.perform(put("/api/books/" + bookA)
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookName\":\"黑入\",\"bookType\":\"PERSONAL\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/categories")
                        .header("Authorization", "Bearer " + tokenB)
                        .param("bookId", String.valueOf(bookA)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/categories/" + l1Id + "/status")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":1}"))
                .andExpect(status().isForbidden());
    }
}
