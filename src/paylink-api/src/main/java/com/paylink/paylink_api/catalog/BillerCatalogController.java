package com.paylink.paylink_api.catalog;

import com.paylink.paylink_api.fees.ServiceCategory;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Biller Catalog REST API: customer listing (FR-7) and admin management (FR-6). */
@RestController
public class BillerCatalogController {

    private final BillerCatalogService catalog;

    public BillerCatalogController(BillerCatalogService catalog) {
        this.catalog = catalog;
    }

    public record BillerRequest(String code, String name, ServiceCategory category) {
    }

    public record ValidationRequest(String serviceCode, Map<String, String> inputs, BigDecimal amount) {
    }

    public record ValidationResponse(boolean valid, List<String> errors) {
    }

    @GetMapping("/api/billers")
    public List<Biller> listActive() {
        return catalog.listActive();
    }

    @GetMapping("/api/billers/{code}")
    public Biller get(@PathVariable String code) {
        return catalog.get(code);
    }

    @PostMapping("/api/billers/{code}/validate")
    public ValidationResponse validate(@PathVariable String code, @RequestBody ValidationRequest request) {
        List<String> errors = catalog.validate(code, request.serviceCode(), request.inputs(), request.amount());
        return new ValidationResponse(errors.isEmpty(), errors);
    }

    @GetMapping("/api/admin/billers")
    public List<Biller> listAll() {
        return catalog.listAll();
    }

    @PostMapping("/api/admin/billers")
    @ResponseStatus(HttpStatus.CREATED)
    public Biller add(@RequestBody BillerRequest request,
                      @RequestHeader(value = "X-Actor", defaultValue = "admin") String actor) {
        return catalog.addBiller(request.code(), request.name(), request.category(), actor);
    }

    @PutMapping("/api/admin/billers/{code}")
    public Biller update(@PathVariable String code, @RequestBody BillerRequest request,
                         @RequestHeader(value = "X-Actor", defaultValue = "admin") String actor) {
        return catalog.updateBiller(code, request.name(), request.category(), actor);
    }

    @PostMapping("/api/admin/billers/{code}/disable")
    public Biller disable(@PathVariable String code,
                          @RequestHeader(value = "X-Actor", defaultValue = "admin") String actor) {
        return catalog.setActive(code, false, actor);
    }

    @PostMapping("/api/admin/billers/{code}/enable")
    public Biller enable(@PathVariable String code,
                         @RequestHeader(value = "X-Actor", defaultValue = "admin") String actor) {
        return catalog.setActive(code, true, actor);
    }

    @PutMapping("/api/admin/billers/{code}/services/{serviceCode}")
    public Biller putService(@PathVariable String code, @PathVariable String serviceCode,
                             @RequestBody PayableService service,
                             @RequestHeader(value = "X-Actor", defaultValue = "admin") String actor) {
        PayableService named = new PayableService(serviceCode, service.name(), service.minAmount(),
                service.maxAmount(), service.fields(), service.active());
        return catalog.putService(code, named, actor);
    }
}
