package com.paylink.paylink_api.catalog;

import com.paylink.paylink_api.audit.AuditLog;
import com.paylink.paylink_api.fees.ServiceCategory;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Public entry point of the Biller Catalog module.
 * Admin: add, edit and disable billers and services (FR-6).
 * Customer: list active billers with their input fields (FR-7) and validate inputs before inquiry.
 */
public class BillerCatalogService {

    private static final String AUDIT_TARGET = "BILLER";

    private final Map<String, Biller> billers = new ConcurrentHashMap<>();
    private final AuditLog auditLog;

    public BillerCatalogService(AuditLog auditLog) {
        this.auditLog = auditLog;
    }

    public Biller addBiller(String code, String name, ServiceCategory category, String actor) {
        if (code == null || !code.matches("[A-Za-z0-9_]{2,32}")) {
            throw new IllegalArgumentException("Biller code must be 2-32 letters, digits or _");
        }
        Biller biller = new Biller(code, name, category, true, List.of());
        if (billers.putIfAbsent(biller.code(), biller) != null) {
            throw new IllegalStateException("Biller already exists: " + biller.code());
        }
        auditLog.record(actor, "ADD_BILLER", AUDIT_TARGET, biller.code(), null, "Added " + name);
        return biller;
    }

    public Biller updateBiller(String code, String name, ServiceCategory category, String actor) {
        Biller updated = billers.compute(code.toUpperCase(), (k, old) -> {
            if (old == null) {
                throw new NoSuchElementException("Biller not found: " + code);
            }
            return new Biller(old.code(), name, category, old.active(), old.services());
        });
        auditLog.record(actor, "EDIT_BILLER", AUDIT_TARGET, updated.code(), null, "Renamed/recategorised");
        return updated;
    }

    public Biller setActive(String code, boolean active, String actor) {
        Biller updated = billers.compute(code.toUpperCase(), (k, old) -> {
            if (old == null) {
                throw new NoSuchElementException("Biller not found: " + code);
            }
            return new Biller(old.code(), old.name(), old.category(), active, old.services());
        });
        auditLog.record(actor, active ? "ENABLE_BILLER" : "DISABLE_BILLER", AUDIT_TARGET, updated.code(), null, null);
        return updated;
    }

    /** Adds or replaces a service of a biller. */
    public Biller putService(String billerCode, PayableService service, String actor) {
        Biller updated = billers.compute(billerCode.toUpperCase(), (k, old) -> {
            if (old == null) {
                throw new NoSuchElementException("Biller not found: " + billerCode);
            }
            List<PayableService> services = new ArrayList<>(old.services());
            services.removeIf(s -> s.code().equalsIgnoreCase(service.code()));
            services.add(service);
            return new Biller(old.code(), old.name(), old.category(), old.active(), services);
        });
        auditLog.record(actor, "PUT_SERVICE", AUDIT_TARGET, updated.code(), null, "Service " + service.code());
        return updated;
    }

    public Biller get(String code) {
        Biller biller = billers.get(code.toUpperCase());
        if (biller == null) {
            throw new NoSuchElementException("Biller not found: " + code);
        }
        return biller;
    }

    /** What customers see: only active billers, and only their active services. */
    public List<Biller> listActive() {
        return billers.values().stream()
                .filter(Biller::active)
                .map(b -> new Biller(b.code(), b.name(), b.category(), true,
                        b.services().stream().filter(PayableService::active).toList()))
                .sorted(Comparator.comparing(Biller::code))
                .toList();
    }

    public List<Biller> listAll() {
        return billers.values().stream().sorted(Comparator.comparing(Biller::code)).toList();
    }

    /**
     * Checks a customer's request against the catalog before any biller is called.
     * Returns an empty list when everything is valid, otherwise one message per problem.
     */
    public List<String> validate(String billerCode, String serviceCode, Map<String, String> inputs, BigDecimal amount) {
        List<String> errors = new ArrayList<>();
        Biller biller = billers.get(billerCode.toUpperCase());
        if (biller == null || !biller.active()) {
            errors.add("Biller " + billerCode + " is not available");
            return errors;
        }
        PayableService service = biller.service(serviceCode).filter(PayableService::active).orElse(null);
        if (service == null) {
            errors.add("Service " + serviceCode + " is not available for " + biller.code());
            return errors;
        }
        for (InputField field : service.fields()) {
            String value = inputs == null ? null : inputs.get(field.name());
            if (value == null || value.isBlank()) {
                errors.add(field.label() + " is required");
            } else if (field.pattern() != null && !value.matches(field.pattern())) {
                errors.add(field.label() + " has an invalid format");
            }
        }
        if (amount != null && (amount.compareTo(service.minAmount()) < 0 || amount.compareTo(service.maxAmount()) > 0)) {
            errors.add("Amount must be between " + service.minAmount() + " and " + service.maxAmount() + " EGP");
        }
        return errors;
    }

    /** The four billers from brief section 2.4. NetCo is batch-only but still listed. */
    public void seedDefaults() {
        if (!billers.isEmpty()) {
            return;
        }
        BigDecimal min = new BigDecimal("5.00");
        BigDecimal max = new BigDecimal("10000.00");
        addBiller("ELECTROCO", "ElectroCo", ServiceCategory.ELECTRICITY, "seed");
        putService("ELECTROCO", new PayableService("ELEC_BILL", "Electricity bill", min, max,
                List.of(new InputField("meterNumber", "Meter number", "[0-9]{8,12}")), true), "seed");
        addBiller("AQUACO", "AquaCo", ServiceCategory.WATER, "seed");
        putService("AQUACO", new PayableService("WATER_BILL", "Water bill", min, max,
                List.of(new InputField("accountNumber", "Water account number", "[0-9]{6,10}")), true), "seed");
        addBiller("TOPUPNET", "TopUpNet", ServiceCategory.MOBILE_TOPUP, "seed");
        putService("TOPUPNET", new PayableService("MOBILE_TOPUP", "Mobile top-up", min, max,
                List.of(new InputField("phoneNumber", "Phone number", "01[0-9]{9}")), true), "seed");
        addBiller("NETCO", "NetCo", ServiceCategory.INTERNET, "seed");
        putService("NETCO", new PayableService("INTERNET_BILL", "Internet bill", min, max,
                List.of(new InputField("subscriberId", "Subscriber ID", "[A-Z0-9]{6,12}")), true), "seed");
    }
}
