

# PayLink — Requirements Document

## 1. Problem Summary

PayLink is a digital wallet and bill-payment backend system designed for the Egyptian market. It allows customers to pay bills using money stored in their digital wallets.

Customers can make payments through the PayLink mobile application or through authorized agents operating from small shops using PayLink terminals.

The system must ensure that payments are processed correctly between customers, wallets, and external billers.

The main challenges include preventing duplicate payments, managing wallet balances and held funds, handling different biller integration protocols, dealing with payment failures and timeouts, and comparing PayLink records with biller settlement files.

PayLink must also support agent commissions, fraud checks, notifications, and the ability to integrate new billers without modifying existing core modules.

The main goal is to ensure that payments are processed correctly, customers' money is protected, and every transaction can be tracked and reviewed when needed.

## 2. Stakeholders

### 2.1 Customers
Customers can register, manage their wallets, check bill amounts, pay bills, view transaction history, and request refunds when applicable.

### 2.2 Agents
Agents operate from small shops using PayLink terminals. They help customers pay their bills and earn commissions on successful payments.

### 2.3 Billers
Billers are companies that provide bills and receive payments, such as ElectroCo, AquaCo, TopUpNet, and NetCo.

### 2.4 Support Employees
Support employees help customers with payment problems, search for payments, and investigate differences between PayLink records and biller records.

### 2.5 Administrators
Administrators manage billers, services, fees, payment limits, promotions, and system settings.

### 2.6 Regulators
Regulators ensure that financial transactions are properly recorded and comply with the required rules.

---

## 3. Functional Requirements (User Stories)

### FR-1 — Customer Registration

**Priority:** Must

**User Story:**

As a customer, I want to create a PayLink account, so that I can use the wallet and bill-payment services.

**Acceptance Criteria:**

- **Given** a customer who does not have an existing account,
- **When** the customer submits valid registration details,
- **Then** the system creates a new account and assigns the Basic verification level.

### FR-2 — Upgrade Customer to Verified

**Priority:** Should

**User Story:**

As a customer, I want to upgrade my account to Verified, so that I can make payments with a higher daily limit.

**Acceptance Criteria:**

- **Given** a customer with a Basic account,
- **When** the customer's account is upgraded to Verified,
- **Then** the system updates the verification level and increases the daily payment limit from 5,000 EGP to 30,000 EGP.

### FR-3 — View Wallet Balance and Transaction History

**Priority:** Must

**User Story:**

As a customer, I want to view my available balance, held balance, and transaction history, so that I can track my wallet funds and previous transactions.

**Acceptance Criteria:**

- **Given** a customer with an existing wallet,
- **When** the customer requests their wallet details,
- **Then** the system displays the available balance, held balance, and transaction history.

### FR-4 — Wallet Top-Up

**Priority:** Must

**User Story:**

As a customer, I want to add money to my wallet using a simulated card payment or agent cash, so that I can use the money to pay bills.

**Acceptance Criteria:**

- **Given** a customer with an existing wallet,
- **When** the customer completes a valid top-up using a simulated card payment or agent cash,
- **Then** the system adds the amount to the wallet and records the balance change in the ledger.

### FR-5 — Record Every Balance Change in the Ledger

**Priority:** Must

**User Story:**

As a system administrator, I want every wallet balance change to be recorded in the ledger, so that all wallet balances can be calculated and tracked correctly.

**Acceptance Criteria:**

- **Given** a wallet balance change occurs,
- **When** money is added, held, spent, or returned to the wallet,
- **Then** the system creates a ledger entry and calculates the wallet balance from ledger entries instead of directly overwriting the balance.

### FR-6 — Manage Billers and Services

**Priority:** Must

**User Story:**

As an admin, I want to add, edit, and disable billers and their services, so that I can manage the available payment providers.

**Acceptance Criteria:**

- **Given** an admin with permission to manage billers,
- **When** the admin adds, edits, or disables a biller or service,
- **Then** the system saves the changes and updates the biller or service availability.

### FR-7 — View Available Billers and Required Fields

**Priority:** Must

**User Story:**

As a customer, I want to see the available billers and the information required by each one, so that I can provide the correct details before making a payment.

**Acceptance Criteria:**

- **Given** a customer using PayLink,
- **When** the customer views the biller list or selects a service,
- **Then** the system displays the available billers and the required input fields for each service, such as a meter number or phone number.

### FR-8 — Bill Inquiry

**Priority:** Must

**User Story:**

As a customer, I want to check my bill before paying, so that I know the bill amount, service fee, and total amount I need to pay.

**Acceptance Criteria:**

- **Given** a customer who has selected a biller and entered the required information,
- **When** the customer requests a bill inquiry,
- **Then** the system retrieves the bill amount and displays the bill amount, service fee, and total amount before payment.

### FR-9 — Pay a Bill Using the Wallet

**Priority:** Must

**User Story:**

As a customer, I want to pay a bill using my PayLink wallet, so that I can complete bill payments without using another payment method.

**Acceptance Criteria:**

- **Given** a customer with enough available wallet balance and a valid bill inquiry,
- **When** the customer confirms the payment,
- **Then** the system starts the payment process, checks the required rules, holds the payment amount, and sends the payment request to the selected biller.

### FR-10 — Prevent Duplicate Payments Using Idempotency

**Priority:** Must

**User Story:**

As a customer, I want repeated payment requests with the same idempotency key to return the original result, so that I am not charged more than once for the same request.

**Acceptance Criteria:**

- **Given** a payment request that has already been processed with a specific idempotency key,
- **When** the same request is sent again using the same key,
- **Then** the system returns the original result without creating another payment or charging the customer again.

### FR-11 — Follow the Payment Life Cycle

**Priority:** Must

**User Story:**

As a system administrator, I want every payment to follow the defined payment life cycle, so that payment states remain consistent and invalid transitions are prevented.

**Acceptance Criteria:**

- **Given** a payment in one of the defined states,
- **When** an event occurs that changes the payment status,
- **Then** the system allows only the following transitions:

| From | To |
|---|---|
| Initiated | FundsHeld |
| Initiated | Rejected |
| FundsHeld | SentToBiller |
| SentToBiller | Completed |
| SentToBiller | Failed |
| SentToBiller | Unknown |
| Unknown | Completed |
| Unknown | Failed |
| Failed | Refunded |

- The system must reject any transition that is not listed above.
- Completed, Rejected, and Refunded are final states.

### FR-12 — Hold and Release Wallet Funds

**Priority:** Must

**User Story:**

As a customer, I want the payment amount to be held before the biller is contacted and released if the payment fails, so that my money is protected during the payment process.

**Acceptance Criteria:**

- **Given** a customer with enough available wallet balance,
- **When** a payment passes the required checks,
- **Then** the system moves the payment amount from the available balance to the held balance before calling the biller.

- **Given** a payment that has failed,
- **When** the failure is confirmed,
- **Then** the system releases the held amount back to the customer's available balance and records the change in the ledger.

### FR-13 — Handle Payment Timeouts and Retries

**Priority:** Must

**User Story:**

As a customer, I want PayLink to handle biller timeouts and retry checking the payment status, so that I can know whether my payment was completed.

**Acceptance Criteria:**

- **Given** a payment request sent to a live biller,
- **When** the biller does not respond within 10 seconds,
- **Then** the system changes the payment state to Unknown, keeps the money held, and informs the customer that the payment is still being processed.

- **Given** a payment in the Unknown state,
- **When** the retry process runs,
- **Then** the system checks the payment status up to 3 times, after 1, 5, and 15 minutes.
- After the 3 retries, the payment waits for reconciliation.

### FR-14 — Handle Asynchronous Callbacks from TopUpNet

**Priority:** Must

**User Story:**

As a system administrator, I want PayLink to receive asynchronous payment callbacks from TopUpNet and ignore duplicate callbacks, so that each payment is processed only once.

**Acceptance Criteria:**

- **Given** a payment request sent to TopUpNet,
- **When** TopUpNet sends a callback with a success or failure result,
- **Then** the system updates the payment state according to the callback result.

- **Given** the system has already processed a callback for a payment,
- **When** the same callback is received again,
- **Then** the system ignores the duplicate callback and logs it without processing the payment again.

### FR-15 — Support Multiple Billers with Different Formats

**Priority:** Must

**User Story:**

As a customer, I want PayLink to support different billers and their communication formats, so that I can pay different types of bills through one system.

**Acceptance Criteria:**

- **Given** the customer selects a supported biller,
- **When** PayLink sends an inquiry or payment request,
- **Then** the system communicates with the selected biller using its required protocol and format:

  - ElectroCo: REST API with JSON.
  - AquaCo: SOAP API with XML.
  - TopUpNet: REST API with JSON and asynchronous callbacks.

- The system must support at least these three billers.
- NetCo batch integration is optional.

### FR-16 — Calculate Service Fees and Promotions

**Priority:** Must

**User Story:**

As a customer, I want PayLink to calculate the correct service fee based on the bill type and active promotions, so that I know the exact total amount before paying.

**Acceptance Criteria:**

- **Given** a customer requesting a bill inquiry,
- **When** the system calculates the service fee,
- **Then** it applies the following rules:

  - Electricity and water: fixed fee of 2.50 EGP.
  - Mobile top-up: 1.5% of the amount, with a minimum fee of 1 EGP.
  - Internet: 2 EGP for amounts up to 200 EGP, and 4 EGP for amounts above 200 EGP.
  - Promotion: the fee is 0 for the selected biller during the configured promotion period.

- The system displays the calculated fee and total amount before the customer confirms the payment.

### FR-17 — Agent-Assisted Payment and Commission

**Priority:** Should

**User Story:**

As an agent, I want to pay a bill on behalf of a customer using the agent terminal, so that I can help customers complete payments and earn a commission.

**Acceptance Criteria:**

- **Given** an agent using the PayLink terminal,
- **When** the agent completes a bill payment on behalf of a customer,
- **Then** the system processes the payment and calculates the agent commission as 40% of the service fee.
- The commission is credited to the agent's wallet only when the payment is completed.

### FR-18 — Enforce Payment Limits

**Priority:** Must

**User Story:**

As a system administrator, I want PayLink to enforce single-payment and daily payment limits, so that customers cannot exceed the allowed payment amounts.

**Acceptance Criteria:**

- **Given** a customer trying to make a payment,
- **When** the payment amount is below 5 EGP or above 10,000 EGP, or the customer's daily payment limit would be exceeded,
- **Then** the system rejects the payment and displays a clear reason.

The daily payment limit is:

- Basic account: 5,000 EGP.
- Verified account: 30,000 EGP.

### FR-19 — Block Accounts with Too Many Payments

**Priority:** Should

**User Story:**

As a system administrator, I want PayLink to detect accounts making too many payments in a short time, so that suspicious payment activity can be controlled.

**Acceptance Criteria:**

- **Given** an account making multiple payment requests,
- **When** the account makes more than 5 payments within 60 seconds,
- **Then** the system blocks the account for 10 minutes and prevents it from making further payments during that period.

### FR-20 — Search Payment History

**Priority:** Must

**User Story:**

As a support employee, I want to search for a payment using its reference number and view its full history, so that I can help customers with payment-related issues.

**Acceptance Criteria:**

- **Given** a support employee with access to payment records,
- **When** the employee searches for a payment using its reference number,
- **Then** the system displays the payment details and its full history, including its status changes.

### FR-21 — Block and Unblock Customer Accounts

**Priority:** Should

**User Story:**

As a support employee, I want to block and unblock customer accounts, so that I can manage accounts that require investigation or have been blocked by mistake.

**Acceptance Criteria:**

- **Given** a support employee with the required permission,
- **When** the employee chooses to block or unblock a customer account,
- **Then** the system updates the account status and prevents or allows the customer to use the account accordingly.

### FR-22 — Send Payment Notifications

**Priority:** Must

**User Story:**

As a customer, I want to receive SMS and push notifications when a payment succeeds or fails, so that I know the result of my payment.

**Acceptance Criteria:**

- **Given** a payment that has reached a final Completed or Failed state,
- **When** the payment result is confirmed,
- **Then** the system sends the customer an SMS and a push notification containing the payment result.

### FR-23 — Retry Failed Notifications

**Priority:** Should

**User Story:**

As a system administrator, I want PayLink to retry failed notifications, so that customers have another chance to receive important payment updates.

**Acceptance Criteria:**

- **Given** an SMS or email notification that fails to send,
- **When** the notification retry process runs,
- **Then** the system retries sending the notification up to 3 times.
- If all retries fail, the system marks the notification as undelivered.

### FR-24 — Update Fees and Limits Without Redeployment

**Priority:** Should

**User Story:**

As an admin, I want to update service fees and payment limits without redeploying the application, so that I can manage business rules easily.

**Acceptance Criteria:**

- **Given** an admin with permission to manage system configurations,
- **When** the admin updates a fee or payment limit,
- **Then** the system saves the new configuration and applies it without requiring an application redeployment.

### FR-25 — Record Audit Logs

**Priority:** Must

**User Story:**

As a system administrator, I want every money movement and admin action to be recorded in an audit log, so that important system activities can be tracked and reviewed.

**Acceptance Criteria:**

- **Given** a money movement or an admin action occurs,
- **When** the action is performed,
- **Then** the system creates an audit record containing who performed the action, when it happened, and why it happened.

### FR-26 — Generate Daily Reconciliation Reports

**Priority:** Should

**User Story:**

As a support employee, I want PayLink to generate a daily reconciliation report using biller settlement files, so that I can identify differences between PayLink records and biller records.

**Acceptance Criteria:**

- **Given** a settlement file received from a biller,
- **When** the daily reconciliation process runs,
- **Then** the system compares the settlement file with PayLink payment records and generates a report showing any differences for support to review.

### FR-27 — Request a Refund for a Completed Payment

**Priority:** Could

**User Story:**

As a customer, I want to request a refund for a completed payment, so that I can ask for my money back when there is a valid reason.

**Acceptance Criteria:**

- **Given** a customer with a completed payment,
- **When** the customer submits a refund request,
- **Then** the system creates a refund request for support to review.
- The refund is processed only after a support employee approves the request.

### FR-28 — View Daily Payment and Financial Reports

**Priority:** Could

**User Story:**

As an admin, I want to view daily payment and financial totals, so that I can monitor PayLink's daily activity and performance.

**Acceptance Criteria:**

- **Given** an admin with permission to view reports,
- **When** the admin requests the daily report,
- **Then** the system displays the daily totals for:
  - Number of payments.
  - Fees earned.
  - Commissions paid.
  - Failed payments per biller.

---

## 4. Non-Functional Requirements (NFRs)

### NFR-1 — Correctness

**Requirement:**

The system must process payments correctly and prevent duplicate charges and negative wallet balances, even when multiple requests happen at the same time.

**Measurement:**

- Zero duplicate charges during duplicate request tests.
- Zero negative wallet balances during concurrency tests.

### NFR-2 — Performance

**Requirement:**

The system must handle a high number of payment requests without significant performance problems.

**Measurement:**

- The system must sustain at least 100 payments per second for 1 minute when tested against the mock billers.

### NFR-3 — Resilience

**Requirement:**

The failure of one biller must not affect payments made through other billers.

**Measurement:**

- When one mock biller is unavailable, the system must continue processing payments through the other available billers.

### NFR-4 — Modifiability

**Requirement:**

The system must allow new billers to be added without changing existing system modules.

**Measurement:**

- Adding a new biller must require changes only to the Biller Integration module and its configuration.
- Existing modules must remain unchanged.

### NFR-5 — Auditability

**Requirement:**

The system must record all money movements and admin actions in an audit log to make them traceable.

**Measurement:**

- 100% of money movements must have an audit record.
- Each audit record must include who performed the action, when it happened, and why it happened.

### NFR-6 — Testability

**Requirement:**

The system must be designed in a way that allows its business logic to be tested easily and reliably.

**Measurement:**

- The domain logic must achieve at least 70% line coverage.
- Test coverage must be measured and reported through the CI pipeline.

---

## 5. Ambiguities & AI Questions Log

The following questions were identified while reviewing the project requirements. Proposed decisions are listed for team discussion and confirmation.

### Q1 — Money Rounding

**Question:**

How should the system handle money amounts that contain more than two decimal places?

**Proposed Decision:**

All final monetary amounts in EGP should be rounded to two decimal places using one consistent rounding rule across the system. Exact decimal types must be used instead of floating-point types.

**Status:** Pending team confirmation.

### Q2 — Overlapping Promotions

**Question:**

What should happen if two promotions for the same biller have overlapping start and end dates?

**Proposed Decision:**

Only one active promotion should be allowed for each biller at a time. The system should reject a new promotion if its dates overlap with an existing promotion for the same biller.

**Status:** Pending team confirmation.

### Q3 — Unknown Payments After Three Retries

**Question:**

What should happen if a payment remains in the Unknown state after all three retry attempts?

**Proposed Decision:**

The payment should remain in the Unknown state and wait for reconciliation. The held funds must not be released automatically until the system confirms whether the biller received the payment.

**Status:** Pending team confirmation.

### Q4 — Duplicate Callback Handling

**Question:**

What should happen if TopUpNet sends the same callback more than once?

**Proposed Decision:**

The system should process the first valid callback only. Any duplicate callback should be ignored and logged without changing the payment result again.

**Status:** Based on the project requirements.

### Q5 — Biller Timeout

**Question:**

What should happen if a biller does not respond within the allowed time?

**Proposed Decision:**

For live billers, the system should use a 10-second timeout. If no response is received, the payment should move to Unknown, and the funds should remain held until the payment result is confirmed.

**Status:** Based on the project requirements.

### Q6 — Agent Commission

**Question:**

When should an agent receive the commission for a payment?

**Proposed Decision:**

The agent should receive 40% of the service fee only after the payment reaches the Completed state. No commission should be credited for failed or rejected payments.

**Status:** Based on the project requirements.

