package com.paylink.paylink_api.wallet;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Wallet REST API: balance and history (FR-3) and top-up (FR-4), addressed by account id. */
@RestController
public class WalletController {

    private final WalletService wallets;

    public WalletController(WalletService wallets) {
        this.wallets = wallets;
    }

    public record TopUpRequest(BigDecimal amount, String source) {
    }

    @GetMapping("/api/accounts/{accountId}/wallet")
    public WalletBalance balance(@PathVariable UUID accountId) {
        return wallets.balance(wallets.walletOf(accountId).getId());
    }

    @GetMapping("/api/accounts/{accountId}/wallet/ledger")
    public List<LedgerEntry> ledger(@PathVariable UUID accountId) {
        return wallets.history(wallets.walletOf(accountId).getId());
    }

    @PostMapping("/api/accounts/{accountId}/wallet/top-up")
    public WalletBalance topUp(@PathVariable UUID accountId, @RequestBody TopUpRequest request,
                               @RequestHeader(value = "X-Actor", required = false) String actor) {
        UUID walletId = wallets.walletOf(accountId).getId();
        String source = request.source() == null ? "CARD" : request.source();
        wallets.topUp(walletId, request.amount(), source, actor == null ? accountId.toString() : actor);
        return wallets.balance(walletId);
    }
}
