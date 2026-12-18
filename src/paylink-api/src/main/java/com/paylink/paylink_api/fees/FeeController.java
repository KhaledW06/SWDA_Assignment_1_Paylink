package com.paylink.paylink_api.fees;

import com.paylink.paylink_api.audit.AuditLog;
import java.math.BigDecimal;
import java.time.Clock;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Fee quote for customers (FR-8) and runtime fee settings for admins (FR-24). */
@RestController
public class FeeController {

    private final FeeCalculator calculator;
    private final AuditLog auditLog;
    private final Clock clock;

    public FeeController(FeeCalculator calculator, AuditLog auditLog, Clock clock) {
        this.calculator = calculator;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    public record QuoteRequest(String billerCode, ServiceCategory category, BigDecimal amount) {
    }

    @PostMapping("/api/fees/quote")
    public FeeQuote quote(@RequestBody QuoteRequest request) {
        return calculator.quote(request.billerCode(), request.category(), request.amount(), clock.instant());
    }

    @GetMapping("/api/admin/fees")
    public FeeProperties current() {
        return calculator.currentSettings();
    }

    @PutMapping("/api/admin/fees")
    public FeeProperties update(@RequestBody FeeProperties settings,
                                @RequestHeader(value = "X-Actor", defaultValue = "admin") String actor) {
        calculator.apply(settings);
        auditLog.record(actor, "EDIT_FEES", "FEES", "settings", null, settings.toString());
        return calculator.currentSettings();
    }
}
