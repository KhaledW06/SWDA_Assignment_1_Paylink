package com.paylink.paylink_api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** API-level test: the core modules are wired, configured from application.properties and reachable over HTTP. */
@SpringBootTest
class CoreModulesApiTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private String register(String phone) throws Exception {
        String body = mvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Sara Ahmed\",\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationLevel").value("BASIC"))
                .andReturn().getResponse().getContentAsString();
        return body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void registerTopUpAndReadBalance() throws Exception {
        String id = register("01011111111");

        mvc.perform(post("/api/accounts/" + id + "/wallet/top-up").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":500.00,\"source\":\"CARD\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(500.00));

        mvc.perform(get("/api/accounts/" + id + "/wallet/ledger"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("TOP_UP"));
    }

    @Test
    void feeQuoteUsesConfiguredValues() throws Exception {
        mvc.perform(post("/api/fees/quote").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"billerCode\":\"ELECTROCO\",\"category\":\"ELECTRICITY\",\"amount\":350.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fee").value(2.50))
                .andExpect(jsonPath("$.total").value(352.50));
    }

    @Test
    void customersSeeSeededBillers() throws Exception {
        mvc.perform(get("/api/billers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void supportBlockIsAudited() throws Exception {
        String id = register("01022222222");

        mvc.perform(post("/api/support/accounts/" + id + "/block").header("X-Actor", "support-1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"fraud report\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(true));

        mvc.perform(get("/api/support/audit").param("targetType", "account").param("targetId", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].action").value("BLOCK"))
                .andExpect(jsonPath("$[1].actor").value("support-1"));
    }

    @Test
    void invalidRegistrationIsBadRequest() throws Exception {
        mvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"X\",\"phone\":\"123\"}"))
                .andExpect(status().isBadRequest());
    }
}
