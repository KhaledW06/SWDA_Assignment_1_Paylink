package com.paylink.paylink_api.audit;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Lets support read the audit trail of one object (FR-20, FR-25). */
@RestController
public class AuditController {

    private final AuditLog auditLog;

    public AuditController(AuditLog auditLog) {
        this.auditLog = auditLog;
    }

    @GetMapping("/api/support/audit")
    public List<AuditEntry> entries(@RequestParam String targetType, @RequestParam String targetId) {
        return auditLog.entriesFor(targetType.toUpperCase(), targetId);
    }
}
