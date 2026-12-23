package com.chrononote.module.auth;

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
class AuthIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanDb() {
        for (String table : new String[]{
                "app_sms_code", "app_user_oauth", "app_refresh_token",
                "app_category", "app_account", "app_book_member", "app_book", "app_user"}) {
            jdbcTemplate.execute("DELETE FROM " + table);
        }
    }

    @Test
    void usernameRegisterLoginRefreshRotationAndLogout() throws Exception {
        String regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"password\":\"Pass1234\",\"nickname\":\"Alice\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        JsonNode regData = objectMapper.readTree(regRes).get("data");
        String refresh1 = regData.get("refreshToken").asText();

        String refRes = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh1 + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String refresh2 = objectMapper.readTree(refRes).get("data").get("refreshToken").asText();
        assertNotEquals(refresh1, refresh2);

        // Old rotated refresh token must fail
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh1 + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh2 + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh2 + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void weChatOneClickLoginBootstrapsOnceAndAllowsSettingInitialPassword() throws Exception {
        mockMvc.perform(get("/api/auth/wechat/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mode").value("mock"));

        String first = mockMvc.perform(post("/api/auth/wechat/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"mock_wx_user1\",\"nickname\":\"拾光微信用户\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isNewUser").value(true))
                .andExpect(jsonPath("$.data.user.hasPassword").value(false))
                .andReturn().getResponse().getContentAsString();
        String accessToken = objectMapper.readTree(first).get("data").get("accessToken").asText();
        long userId = objectMapper.readTree(first).get("data").get("user").get("id").asLong();

        String second = mockMvc.perform(post("/api/auth/wechat/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"mock_wx_user1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isNewUser").value(false))
                .andReturn().getResponse().getContentAsString();
        assertEquals(userId, objectMapper.readTree(second).get("data").get("user").get("id").asLong());

        // Passwordless WeChat user sets initial password without oldPassword
        mockMvc.perform(put("/api/auth/password")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"NewPass123\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/profile")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasPassword").value(true));

        // Now changing password requires oldPassword
        mockMvc.perform(put("/api/auth/password")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"AnotherPass123\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/auth/password")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"NewPass123\",\"newPassword\":\"AnotherPass123\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void phoneSmsRegisterAndLoginEnforceFormatCooldownReplayAndMaxAttempts() throws Exception {
        // Invalid phone
        mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"12345\",\"scene\":\"REGISTER\"}"))
                .andExpect(status().isBadRequest());

        // Send register SMS
        String smsRes = mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"scene\":\"REGISTER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.devCode").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String code = objectMapper.readTree(smsRes).get("data").get("devCode").asText();

        // 60s cooldown -> 429
        mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"scene\":\"REGISTER\"}"))
                .andExpect(status().isTooManyRequests());

        // Register with phone + SMS code
        mockMvc.perform(post("/api/auth/phone/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"code\":\"" + code + "\",\"password\":\"PhonePass1\",\"nickname\":\"手机用户\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());

        // Already registered -> 409
        mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"scene\":\"REGISTER\"}"))
                .andExpect(status().isConflict());

        // Login unregistered phone -> 404
        mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13900139000\",\"scene\":\"LOGIN\"}"))
                .andExpect(status().isNotFound());

        // Phone password login
        mockMvc.perform(post("/api/auth/phone/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"loginType\":\"PASSWORD\",\"password\":\"PhonePass1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());

        // Send login SMS and verify code replay rejection
        String loginSms = mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"scene\":\"LOGIN\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String loginCode = objectMapper.readTree(loginSms).get("data").get("devCode").asText();

        mockMvc.perform(post("/api/auth/phone/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"loginType\":\"SMS_CODE\",\"code\":\"" + loginCode + "\"}"))
                .andExpect(status().isOk());

        // Replay same code -> 400
        mockMvc.perform(post("/api/auth/phone/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13800138000\",\"loginType\":\"SMS_CODE\",\"code\":\"" + loginCode + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void smsCodeInvalidatedAfterFiveWrongAttempts() throws Exception {
        String smsRes = mockMvc.perform(post("/api/auth/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13700137000\",\"scene\":\"REGISTER\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String validCode = objectMapper.readTree(smsRes).get("data").get("devCode").asText();
        String wrongCode = validCode.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/phone/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"phone\":\"13700137000\",\"code\":\"" + wrongCode + "\",\"password\":\"PhonePass1\"}"))
                    .andExpect(status().isBadRequest());
        }

        // Valid code must now be rejected because max 5 attempts invalidated it
        mockMvc.perform(post("/api/auth/phone/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13700137000\",\"code\":\"" + validCode + "\",\"password\":\"PhonePass1\"}"))
                .andExpect(status().isBadRequest());
    }
}
