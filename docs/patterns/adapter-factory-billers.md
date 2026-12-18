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

It used one `escape()` for both JSON and XML. It turned `<` into `&lt;`, which breaks JSON.
I split it into `escapeJson` and `escapeXml`.

The adapters read JSON/XML with regex. It works because the mock responses are simple. A real
biller with nested or reordered fields would break it, so production code would use Jackson / JAXB.

Timeouts are handled differently on purpose. A timeout in inquiry throws an exception: nothing was
paid, so it is safe to retry. A timeout in payment returns `TIMEOUT`: the money is held and we do
not know what the biller did, so the payment goes to Unknown, not refunded.

TopUpNet has no status endpoint, so `queryStatus` always says `PENDING`. An Unknown top-up is
settled only by the callback or by reconciliation.

ElectroCo v2 changed only `ElectroCoAdapter`, its test and the config. Payment processing did not
change at all.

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
