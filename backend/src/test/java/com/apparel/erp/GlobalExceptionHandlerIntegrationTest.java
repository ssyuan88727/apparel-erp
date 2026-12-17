package com.apparel.erp;

import com.apparel.erp.auth.domain.User;
import com.apparel.erp.auth.mapper.UserMapper;
import com.apparel.erp.common.security.JwtTokenProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class GlobalExceptionHandlerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private String bearerToken() {
        User admin = userMapper.findByUsername("testadmin")
                .orElseThrow(() -> new IllegalStateException("AdminInitializer should have created testadmin"));
        return "Bearer " + jwtTokenProvider.generateToken(admin.getId(), admin.getUsername());
    }

    @Test
    @DisplayName("SIT-002: DELETE /api/v1/spus/1 應回傳 405 Method Not Allowed 與統一 ErrorResponse")
    void deleteSpuShouldReturn405MethodNotAllowed() throws Exception {
        MvcResult result = mockMvc.perform(delete("/api/v1/spus/1")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"))
                .andReturn();

        System.out.println("[SIT-002 VERIFY] DELETE /api/v1/spus/1 -> HTTP "
                + result.getResponse().getStatus() + " " + result.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("SIT-002: 不存在的靜態/API 路徑應回傳 404 Not Found 與統一 ErrorResponse")
    void nonexistentPathShouldReturn404NotFound() throws Exception {
        mockMvc.perform(get("/api/v1/nonexistent-sit002-endpoint")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("SIT-005: 排除 UserDetailsServiceAutoConfiguration 後 /api/v1/auth/login 仍正常運作")
    void authLoginShouldWorkWithoutInMemoryUserDetailsManager() throws Exception {
        String loginBody = """
                {
                  "username": "testadmin",
                  "password": "TestPassword!2026"
                }
                """;
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }
}
