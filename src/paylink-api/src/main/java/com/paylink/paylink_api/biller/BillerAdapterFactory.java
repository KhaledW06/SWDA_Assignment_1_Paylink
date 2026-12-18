package com.paylink.paylink_api.biller;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class BillerAdapterFactory {

    private final Map<String, BillerAdapter> adaptersByCode;

    public BillerAdapterFactory(List<BillerAdapter> adapters) {
        this.adaptersByCode = adapters.stream()
                .collect(Collectors.toUnmodifiableMap(
                        adapter -> adapter.billerCode().toUpperCase(Locale.ROOT),
                        Function.identity()));
    }

    public BillerAdapter getAdapter(String billerCode) {
        if (billerCode == null || billerCode.isBlank()) {
            throw new IllegalArgumentException("Biller code is required");
        }
        BillerAdapter adapter = adaptersByCode.get(billerCode.trim().toUpperCase(Locale.ROOT));
        if (adapter == null) {
            throw new NoSuchElementException("Unsupported biller: " + billerCode);
        }
        return adapter;
    }
}