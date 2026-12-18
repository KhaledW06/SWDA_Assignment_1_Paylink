# Pattern note — Adapter + Factory (Biller Integration)

**Folder:** `src/paylink-api/src/main/java/com/paylink/paylink_api/billers/`
**Tests:** `billers/BillerAdaptersTest.java` (13), `hardcases/HardCase8NewBillerTest.java`, ElectroCo v2 change request

## Problem

Three live billers, three protocols (brief 2.4): ElectroCo is fast REST/JSON, AquaCo is slow
SOAP-style XML with its own field names and error codes, TopUpNet answers "accepted" and calls
back later. ElectroCo then moves to a signed v2 API with amounts in piasters. If Payment
Processing knew any of this, every biller change would edit the payment code, and adding a biller
(hard case #8) would touch the modules the brief says must stay unchanged.

## Code before (the design that was rejected)

There was no biller code before Phase 2. The first shape the AI proposed put the HTTP calls in the
payment flow, selected by biller code:

```java
if (biller.equals("ELECTROCO")) {
    String json = http.post(electroUrl + "/payments", "{\"amount\":\"" + amount + "\" ...}");
    ok = json.contains("PAID");
} else if (biller.equals("AQUACO")) {
    String xml = http.post(aquaUrl, "<PaymentRequest><PaidAmount>" + amount + "...");
    ok = !xml.contains("<Fault>");
} // ... and a third branch for TopUpNet's 202 + callback
```

## AI refactoring prompt

*Honesty note: the request in the session was "do everything still missing in the project". The
prompt below states the constraints the AI worked under; it was written afterwards.*

> **Role:** senior Java developer. **Context:** PayLink, Spring Boot 4; mock billers in
> `mock-billers/MockBillers.java`; payment states in `payment/state`. **Task:** one adapter per
> biller behind one interface, and a factory that returns the adapter for a biller code.
> **Constraints:** a 10 s timeout must become a result (Unknown), never an exception; keep the
> biller's own error code and message for the SMS; money stays `BigDecimal` pounds inside PayLink;
> adding a biller must not edit Payment Processing. **Output:** interface, result type, three
> adapters, factory, tests against an in-process HTTP stub.

## AI answer (summary)

`BillerAdapter` (`inquire`, `pay`, `queryStatus`) returns a normalised `BillerResult`
(`CONFIRMED`, `REFUSED` + code/message, `PENDING`, `TIMEOUT`, `NOT_FOUND`).
`ElectroCoAdapter`, `AquaCoAdapter`, `TopUpNetAdapter` each translate one protocol.
`BillerAdapterFactory` receives every adapter bean from Spring and indexes them by `billerCode()`.

## Critique of the AI answer

> ✍️ **Owner of this module: review these points and rewrite them in your own words before submission.**

1. **Bug, fixed:** the first shared helper had one `escape()` that turned `<` into `&lt;` and was
   used for both JSON and XML, so a JSON body could have been corrupted. Split into
   `escapeJson` and `escapeXml`.
2. **Hand-written JSON/XML parsing.** Regex extraction is enough for the mock's flat documents but
   would break on nested or reordered real payloads. A real integration should use Jackson / JAXB.
3. **Inquiry vs payment errors differ on purpose:** an inquiry timeout throws
   `BillerUnavailableException` (safe to retry), a payment timeout returns `TIMEOUT` (money is held,
   so it must go to Unknown). The AI got this right; worth defending in the discussion.
4. **TopUpNet `queryStatus` always returns `PENDING`** because the mock has no status endpoint, so
   Unknown top-ups only settle via callback or reconciliation.
5. **Checked:** ElectroCo v2 changed only `ElectroCoAdapter`, its test, and configuration
   (see `docs/change-request-electroco-v2.md`).

## Final code

```java
public interface BillerAdapter {
    String billerCode();
    BillInquiry inquire(String accountNumber);
    BillerResult pay(BillerPaymentRequest request);   // TIMEOUT is a result, not an exception
    BillerResult queryStatus(String reference);
}

@Component
public class BillerAdapterFactory {
    public BillerAdapterFactory(List<BillerAdapter> adapters) { /* index by billerCode() */ }
    public BillerAdapter forBiller(String billerCode) { /* or NoSuchElementException */ }
}

// Payment Processing, the only call site:
BillerResult result = billers.forBiller(biller.code()).pay(new BillerPaymentRequest(ref, accountNumber, amount));
```
