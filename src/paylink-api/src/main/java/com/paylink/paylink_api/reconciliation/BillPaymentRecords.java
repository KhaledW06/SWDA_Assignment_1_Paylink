package com.paylink.paylink_api.reconciliation;

import com.paylink.paylink_api.billpay.BillPayment;
import com.paylink.paylink_api.billpay.BillPaymentService;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

/** Adapter from Payment Processing to the Reconciliation port. */
public class BillPaymentRecords implements PaymentRecords {

    private final BillPaymentService payments;

    public BillPaymentRecords(BillPaymentService payments) {
        this.payments = payments;
    }

    @Override
    public List<Snapshot> forBiller(String billerCode) {
        return payments.find(null, billerCode).stream().map(BillPaymentRecords::snapshot).toList();
    }

    @Override
    public Optional<Snapshot> byReference(String reference) {
        try {
            return Optional.of(snapshot(payments.byReference(reference)));
        } catch (NoSuchElementException e) {
            return Optional.empty();
        }
    }

    @Override
    public boolean confirmUnknown(String reference) {
        return payments.confirmFromSettlement(reference);
    }

    @Override
    public boolean failUnknown(String reference) {
        return payments.failFromSettlement(reference);
    }

    private static Snapshot snapshot(BillPayment p) {
        return new Snapshot(p.reference(), p.billerCode(), p.status().name(), p.amount());
    }
}
