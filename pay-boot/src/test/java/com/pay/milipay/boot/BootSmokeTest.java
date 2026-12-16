package com.pay.milipay.boot;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "pay.security.token-secret=test-only-secret")
@AutoConfigureMockMvc
class BootSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void health_is_up_without_database() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void helper_ping_is_unsigned_and_enveloped() throws Exception {
        mockMvc.perform(get("/v1/helper/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.request_id").isNotEmpty())
                .andExpect(jsonPath("$.trace_id").isNotEmpty());
    }

    @Test
    void account_without_token_returns_401_enveloped() throws Exception {
        mockMvc.perform(get("/v1/account/user"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300004"))
                .andExpect(jsonPath("$.request_id").isNotEmpty())
                .andExpect(jsonPath("$.action").value("NONE"));
    }

    @Test
    void invalid_pay_request_returns_400_not_200() throws Exception {
        mockMvc.perform(post("/v1/pay/unified")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("10100001"))
                .andExpect(jsonPath("$.request_id").isNotEmpty())
                .andExpect(jsonPath("$.doc_url").isNotEmpty());
    }

    @Test
    void unknown_path_returns_404_same_shape() throws Exception {
        mockMvc.perform(get("/v1/not-exists"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("70300002"))
                .andExpect(jsonPath("$.request_id").isNotEmpty());
    }

    @Test
    void trace_id_is_propagated_from_header() throws Exception {
        mockMvc.perform(get("/v1/helper/ping").header("X-Request-Id", "req_test_1")
                        .header("X-Trace-Id", "tr_test_1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.request_id").value("req_test_1"))
                .andExpect(jsonPath("$.trace_id").value("tr_test_1"));
    }
}
