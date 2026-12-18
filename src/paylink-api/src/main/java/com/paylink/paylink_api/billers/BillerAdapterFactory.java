package com.paylink.paylink_api.billers;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Factory pattern: returns the adapter for a biller code. Spring hands it every BillerAdapter
 * bean, so a new biller is a new adapter class plus catalog data; this class does not change.
 */
@Component
public class BillerAdapterFactory {

    private final Map<String, BillerAdapter> adapters;

    public BillerAdapterFactory(List<BillerAdapter> adapters) {
        this.adapters = adapters.stream()
                .collect(Collectors.toUnmodifiableMap(a -> a.billerCode().toUpperCase(), Function.identity()));
    }

    public BillerAdapter forBiller(String billerCode) {
        BillerAdapter adapter = adapters.get(billerCode.toUpperCase());
        if (adapter == null) {
            throw new NoSuchElementException("No integration for biller " + billerCode);
        }
        return adapter;
    }

    public boolean supports(String billerCode) {
        return adapters.containsKey(billerCode.toUpperCase());
    }
}
