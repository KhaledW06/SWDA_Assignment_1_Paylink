package com.paylink.paylink_api.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink_api.audit.AuditEntry;
import com.paylink.paylink_api.audit.AuditLog;
import com.paylink.paylink_api.fees.ServiceCategory;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BillerCatalogServiceTest {

    private AuditLog auditLog;
    private BillerCatalogService catalog;

    @BeforeEach
    void setUp() {
        auditLog = new AuditLog(Clock.systemUTC());
        catalog = new BillerCatalogService(auditLog);
        catalog.seedDefaults();
    }

    @Test
    void seedContainsTheFourBillersWithTheirInputFields() {
        List<Biller> billers = catalog.listActive();

        assertEquals(List.of("AQUACO", "ELECTROCO", "NETCO", "TOPUPNET"), billers.stream().map(Biller::code).toList());
        InputField meter = catalog.get("ELECTROCO").service("ELEC_BILL").orElseThrow().fields().get(0);
        assertEquals("meterNumber", meter.name());
    }

    @Test
    void adminCanAddANewBillerWithoutTouchingOtherModules() {
        catalog.addBiller("GASCO", "GasCo", ServiceCategory.WATER, "admin-1");
        catalog.putService("GASCO", new PayableService("GAS_BILL", "Gas bill", new BigDecimal("5.00"),
                new BigDecimal("3000.00"), List.of(new InputField("meterNumber", "Gas meter", "[0-9]{8}")), true),
                "admin-1");

        assertTrue(catalog.listActive().stream().anyMatch(b -> b.code().equals("GASCO")));
    }

    @Test
    void billerCodesAreUnique() {
        assertThrows(IllegalStateException.class,
                () -> catalog.addBiller("electroco", "Copy", ServiceCategory.ELECTRICITY, "admin-1"));
    }

    @Test
    void disabledBillerIsHiddenFromCustomersButKeptForAdmins() {
        catalog.setActive("AQUACO", false, "admin-1");

        assertFalse(catalog.listActive().stream().anyMatch(b -> b.code().equals("AQUACO")));
        assertEquals(4, catalog.listAll().size());
        assertEquals(List.of("Biller AQUACO is not available"),
                catalog.validate("AQUACO", "WATER_BILL", Map.of("accountNumber", "123456"), new BigDecimal("50")));
    }

    @Test
    void adminCanEditABiller() {
        catalog.updateBiller("NETCO", "NetCo Fiber", ServiceCategory.INTERNET, "admin-1");

        assertEquals("NetCo Fiber", catalog.get("NETCO").name());
    }

    @Test
    void validInputPassesValidation() {
        List<String> errors = catalog.validate("ELECTROCO", "ELEC_BILL",
                Map.of("meterNumber", "123456789"), new BigDecimal("350.00"));

        assertTrue(errors.isEmpty(), errors.toString());
    }

    @Test
    void missingOrMalformedFieldsAreReported() {
        assertEquals(List.of("Meter number is required"),
                catalog.validate("ELECTROCO", "ELEC_BILL", Map.of(), new BigDecimal("350.00")));
        assertEquals(List.of("Meter number has an invalid format"),
                catalog.validate("ELECTROCO", "ELEC_BILL", Map.of("meterNumber", "12ab"), new BigDecimal("350.00")));
    }

    @Test
    void amountOutsideTheServiceRangeIsReported() {
        List<String> errors = catalog.validate("TOPUPNET", "MOBILE_TOPUP",
                Map.of("phoneNumber", "01012345678"), new BigDecimal("4.00"));

        assertEquals(1, errors.size());
        assertTrue(errors.get(0).startsWith("Amount must be between"));
    }

    @Test
    void adminChangesAreAudited() {
        catalog.setActive("NETCO", false, "admin-9");

        List<AuditEntry> audit = auditLog.entriesFor("BILLER", "NETCO");

        assertEquals("DISABLE_BILLER", audit.get(audit.size() - 1).action());
        assertEquals("admin-9", audit.get(audit.size() - 1).actor());
    }
}
