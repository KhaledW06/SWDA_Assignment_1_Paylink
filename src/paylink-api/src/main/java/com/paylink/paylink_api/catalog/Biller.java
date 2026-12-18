package com.paylink.paylink_api.catalog;

import com.paylink.paylink_api.fees.ServiceCategory;
import java.util.List;
import java.util.Optional;

/** Immutable snapshot of a biller; the catalog replaces it on every admin change. */
public record Biller(String code, String name, ServiceCategory category, boolean active, List<PayableService> services) {

    public Biller {
        code = code.toUpperCase();
        services = List.copyOf(services);
    }

    public Optional<PayableService> service(String serviceCode) {
        return services.stream().filter(s -> s.code().equalsIgnoreCase(serviceCode)).findFirst();
    }
}
