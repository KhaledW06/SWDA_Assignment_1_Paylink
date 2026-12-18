package com.paylink.paylink_api.accounts;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Accounts REST API. The caller identity comes from X-Actor until authentication is added. */
@RestController
public class AccountController {

    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    public record RegisterRequest(String fullName, String phone, AccountType type) {
    }

    public record ReasonRequest(String reason) {
    }

    public record AccountResponse(UUID id, String fullName, String phone, AccountType type,
                                  VerificationLevel verificationLevel, boolean blocked) {
        static AccountResponse from(Account a) {
            return new AccountResponse(a.getId(), a.getFullName(), a.getPhone(), a.getType(),
                    a.getVerificationLevel(), a.isBlocked());
        }
    }

    @PostMapping("/api/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse register(@RequestBody RegisterRequest request) {
        AccountType type = request.type() == null ? AccountType.CUSTOMER : request.type();
        return AccountResponse.from(accounts.register(request.fullName(), request.phone(), type));
    }

    @GetMapping("/api/accounts/{id}")
    public AccountResponse get(@PathVariable UUID id) {
        return AccountResponse.from(accounts.get(id));
    }

    @PostMapping("/api/admin/accounts/{id}/verify")
    public AccountResponse verify(@PathVariable UUID id,
                                  @RequestHeader(value = "X-Actor", defaultValue = "admin") String actor) {
        return AccountResponse.from(accounts.verify(id, actor));
    }

    @PostMapping("/api/support/accounts/{id}/block")
    public AccountResponse block(@PathVariable UUID id, @RequestBody ReasonRequest request,
                                 @RequestHeader(value = "X-Actor", defaultValue = "support") String actor) {
        return AccountResponse.from(accounts.block(id, actor, request.reason()));
    }

    @PostMapping("/api/support/accounts/{id}/unblock")
    public AccountResponse unblock(@PathVariable UUID id, @RequestBody ReasonRequest request,
                                   @RequestHeader(value = "X-Actor", defaultValue = "support") String actor) {
        return AccountResponse.from(accounts.unblock(id, actor, request.reason()));
    }
}
