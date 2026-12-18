package com.paylink.paylink_api;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** API level: payment endpoints are wired and the OpenAPI document lists every endpoint (brief 3.4: 20+). */
@SpringBootTest
class BillPaymentApiTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void invalidMeterNumberIsABadRequestWithTheReason() throws Exception {
        String id = mvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Sara\",\"phone\":\"01099988877\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()
                .replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        mvc.perform(post("/api/bill-payments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":\"" + id + "\",\"billerCode\":\"ELECTROCO\",\"serviceCode\":\"ELEC_BILL\","
                                + "\"inputs\":{\"meterNumber\":\"12\"},\"amount\":\"350.00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Meter number has an invalid format"));
    }

    @Test
    void unknownPaymentReferenceIsNotFound() throws Exception {
        mvc.perform(get("/api/support/payments").param("reference", "nope"))
                .andExpect(status().isNotFound());
    }

    @Test
    void openApiDocumentListsAtLeastTwentyOperations() throws Exception {
        String doc = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("PayLink API"))
                .andReturn().getResponse().getContentAsString();

        // keep a copy for docs/openapi.json (refreshed on every test run)
        java.nio.file.Files.writeString(java.nio.file.Path.of("target", "openapi.json"), doc);

        Matcher operations = Pattern.compile("\"operationId\"").matcher(doc);
        int count = 0;
        while (operations.find()) {
            count++;
        }
        assertTrue(count >= 20, "only " + count + " operations documented");
        assertTrue(doc.contains("/api/bill-payments"));
        assertTrue(doc.contains("/api/callbacks/topupnet"));
        assertTrue(doc.contains("/api/admin/reconciliation/{billerCode}"));
    }
}
