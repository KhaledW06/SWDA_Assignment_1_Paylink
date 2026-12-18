package com.paylink.paylink_api.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI document at /v3/api-docs (JSON) and /v3/api-docs.yaml; Swagger UI at /swagger-ui.html. */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI paylinkOpenApi() {
        return new OpenAPI().info(new Info()
                .title("PayLink API")
                .version("2.0")
                .description("Bill payments over a wallet: accounts, wallet ledger, biller catalog, bill inquiry and "
                        + "payment, fees, fraud checks, callbacks, support search, reconciliation and audit. "
                        + "Money is a string with 2 decimals (EGP). Send Idempotency-Key on POST /api/bill-payments."));
    }
}
