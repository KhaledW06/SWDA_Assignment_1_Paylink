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

## AI refactoring prompt (restated in structured form)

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

### 1. One escape function for JSON and XML
- **Issue:** the AI wrote one `escape()` and used it for both JSON and XML bodies.
- **Example:** any value containing `<` would be sent as `&lt;` inside a JSON body, which JSON
  does not decode, so the biller would receive the wrong text.
- **Fix:** split it into `escapeJson` and `escapeXml`, one per format.

### 2. Parsing responses with regex
- **Issue:** the adapters read JSON/XML with regex instead of a real parser.
- **Example:** if a real biller puts the fields in another order or nests them, the regex finds nothing.
- **Fix:** accepted for the mock, because its responses are simple and flat. Production code should
  use Jackson / JAXB.

### 3. Timeout in inquiry vs timeout in payment (kept)
- **Issue:** none; the AI got this right, and it is worth explaining.
- **Example:** an inquiry timeout throws `BillerUnavailableException` (nothing was paid, safe to
  retry). A payment timeout returns `TIMEOUT`, because the money is held and we do not know what the
  biller did.
- **Fix:** kept as is; the payment goes to Unknown, never refunded automatically.

### 4. TopUpNet has no status endpoint
- **Issue:** `queryStatus` for TopUpNet always returns `PENDING`.
- **Example:** an Unknown top-up is not settled by the 1/5/15-minute re-queries.
- **Fix:** accepted; it is settled by the TopUpNet callback or by reconciliation.

### 5. Does the pattern really isolate change? (checked)
- **Issue:** the pattern must keep biller changes inside one class.
- **Example:** the ElectroCo v2 change (piasters, HMAC signature).
- **Fix:** checked: it changed only `ElectroCoAdapter`, its test and the config.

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
