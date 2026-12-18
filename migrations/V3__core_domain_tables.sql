-- V3: core money & catalog tables (Accounts and Wallet, Biller Catalog,
-- Fees and Commissions, Fraud Checks, Payment history, Audit, Reconciliation).
-- Dialect: SQL Server (same as V1/V2).
-- GO separates batches: SQL Server cannot use a column in the same batch that adds it.
-- Rule: every money column is DECIMAL(18,2); no FLOAT/REAL anywhere.

------------------------------------------------------------------------
-- Accounts and Wallet
------------------------------------------------------------------------
ALTER TABLE users ADD
  phone               NVARCHAR(32) NULL,
  account_type        NVARCHAR(16) NOT NULL CONSTRAINT df_users_account_type DEFAULT 'CUSTOMER',
  verification_level  NVARCHAR(16) NOT NULL CONSTRAINT df_users_verification DEFAULT 'BASIC',
  blocked             BIT          NOT NULL CONSTRAINT df_users_blocked DEFAULT 0;
GO

ALTER TABLE users ADD
  CONSTRAINT chk_users_account_type CHECK (account_type IN ('CUSTOMER', 'AGENT', 'SYSTEM')),
  CONSTRAINT chk_users_verification CHECK (verification_level IN ('BASIC', 'VERIFIED'));
GO

-- Ledger is append-only. "amount" moves the available balance,
-- "held_amount" moves the held balance. Balances = SUM over entries (FR-5).
ALTER TABLE ledger_entries ADD
  held_amount  DECIMAL(18, 2) NOT NULL CONSTRAINT df_ledger_held DEFAULT 0.00,
  reference    NVARCHAR(64)   NULL,
  created_by   NVARCHAR(128)  NOT NULL CONSTRAINT df_ledger_created_by DEFAULT 'system',
  reason       NVARCHAR(255)  NULL;
GO

ALTER TABLE ledger_entries ADD
  CONSTRAINT chk_ledger_entry_type CHECK (entry_type IN
    ('TOP_UP', 'HOLD', 'RELEASE', 'CHARGE', 'FEE_INCOME', 'COMMISSION', 'REFUND'));
GO

CREATE INDEX ix_ledger_wallet ON ledger_entries (wallet_id, created_at);
GO

-- Temporary blocks (velocity rule: 10 minutes) and manual blocks by support (FR-19, FR-21)
CREATE TABLE account_blocks (
  id            BIGINT IDENTITY(1,1) PRIMARY KEY,
  user_id       BIGINT         NOT NULL REFERENCES users(id),
  reason        NVARCHAR(255)  NOT NULL,
  blocked_by    NVARCHAR(128)  NOT NULL,
  blocked_from  DATETIMEOFFSET NOT NULL DEFAULT SYSDATETIMEOFFSET(),
  blocked_until DATETIMEOFFSET NULL      -- NULL = until unblocked by support
);
GO

------------------------------------------------------------------------
-- Biller Catalog (FR-6, FR-7)
------------------------------------------------------------------------
ALTER TABLE billers ADD
  category NVARCHAR(32) NOT NULL CONSTRAINT df_billers_category DEFAULT 'ELECTRICITY';
GO

ALTER TABLE billers ADD
  CONSTRAINT chk_billers_category CHECK (category IN ('ELECTRICITY', 'WATER', 'MOBILE_TOPUP', 'INTERNET'));
GO

CREATE TABLE biller_services (
  id          BIGINT IDENTITY(1,1) PRIMARY KEY,
  biller_id   BIGINT         NOT NULL REFERENCES billers(id),
  code        NVARCHAR(64)   NOT NULL,
  name        NVARCHAR(255)  NOT NULL,
  min_amount  DECIMAL(18, 2) NOT NULL DEFAULT 5.00,
  max_amount  DECIMAL(18, 2) NOT NULL DEFAULT 10000.00,
  active      BIT            NOT NULL DEFAULT 1,
  CONSTRAINT uq_biller_services_code UNIQUE (biller_id, code),
  CONSTRAINT chk_biller_services_range CHECK (min_amount > 0.00 AND max_amount >= min_amount)
);
GO

CREATE TABLE biller_service_fields (
  id          BIGINT IDENTITY(1,1) PRIMARY KEY,
  service_id  BIGINT        NOT NULL REFERENCES biller_services(id),
  field_name  NVARCHAR(64)  NOT NULL,   -- e.g. meterNumber, phoneNumber
  label       NVARCHAR(128) NOT NULL,
  pattern     NVARCHAR(128) NULL,       -- validation regex
  required    BIT           NOT NULL DEFAULT 1,
  CONSTRAINT uq_service_field UNIQUE (service_id, field_name)
);
GO

------------------------------------------------------------------------
-- Fees and Commissions (FR-16, FR-17, FR-24): values are data, not code
------------------------------------------------------------------------
CREATE TABLE fee_rules (
  id             BIGINT IDENTITY(1,1) PRIMARY KEY,
  category       NVARCHAR(32)   NOT NULL UNIQUE,
  strategy       NVARCHAR(16)   NOT NULL,          -- FIXED, PERCENTAGE, TIERED
  fixed_fee      DECIMAL(18, 2) NULL,
  percentage     DECIMAL(9, 6)  NULL,              -- 0.015000 = 1.5 %
  minimum_fee    DECIMAL(18, 2) NULL,
  tier_threshold DECIMAL(18, 2) NULL,
  fee_up_to      DECIMAL(18, 2) NULL,
  fee_above      DECIMAL(18, 2) NULL,
  updated_by     NVARCHAR(128)  NOT NULL DEFAULT 'system',
  updated_at     DATETIMEOFFSET NOT NULL DEFAULT SYSDATETIMEOFFSET(),
  CONSTRAINT chk_fee_rules_strategy CHECK (strategy IN ('FIXED', 'PERCENTAGE', 'TIERED'))
);
GO

CREATE TABLE promotions (
  id          BIGINT IDENTITY(1,1) PRIMARY KEY,
  biller_id   BIGINT         NOT NULL REFERENCES billers(id),
  starts_at   DATETIMEOFFSET NOT NULL,
  ends_at     DATETIMEOFFSET NOT NULL,
  created_by  NVARCHAR(128)  NOT NULL,
  CONSTRAINT chk_promotion_window CHECK (ends_at > starts_at)
);
GO

-- Generic key/value settings: limits, velocity rule, commission rate, timeouts
CREATE TABLE system_configs (
  config_key   NVARCHAR(128)  NOT NULL PRIMARY KEY,
  config_value NVARCHAR(255)  NOT NULL,
  description  NVARCHAR(255)  NULL,
  updated_by   NVARCHAR(128)  NOT NULL DEFAULT 'system',
  updated_at   DATETIMEOFFSET NOT NULL DEFAULT SYSDATETIMEOFFSET()
);
GO

INSERT INTO system_configs (config_key, config_value, description) VALUES
  ('limits.daily.basic',          '5000.00',  'Daily payment limit for BASIC accounts (EGP)'),
  ('limits.daily.verified',       '30000.00', 'Daily payment limit for VERIFIED accounts (EGP)'),
  ('limits.payment.min',          '5.00',     'Minimum single payment (EGP)'),
  ('limits.payment.max',          '10000.00', 'Maximum single payment (EGP)'),
  ('fraud.velocity.max-payments', '5',        'Payments allowed inside the velocity window'),
  ('fraud.velocity.window-seconds','60',      'Velocity window'),
  ('fraud.velocity.block-minutes','10',       'Block duration after the velocity rule fires'),
  ('commission.agent-rate',       '0.40',     'Agent commission as a share of the service fee');
GO

INSERT INTO fee_rules (category, strategy, fixed_fee, percentage, minimum_fee, tier_threshold, fee_up_to, fee_above) VALUES
  ('ELECTRICITY',  'FIXED',      2.50, NULL,     NULL, NULL,   NULL, NULL),
  ('WATER',        'FIXED',      2.50, NULL,     NULL, NULL,   NULL, NULL),
  ('MOBILE_TOPUP', 'PERCENTAGE', NULL, 0.015000, 1.00, NULL,   NULL, NULL),
  ('INTERNET',     'TIERED',     NULL, NULL,     NULL, 200.00, 2.00, 4.00);
GO

------------------------------------------------------------------------
-- Payment Processing support tables (FR-10, FR-11, FR-20)
------------------------------------------------------------------------
ALTER TABLE payments ADD
  reference       NVARCHAR(64) NULL,
  agent_id        BIGINT       NULL REFERENCES users(id),
  service_id      BIGINT       NULL REFERENCES biller_services(id),
  failure_reason  NVARCHAR(255) NULL;
GO

CREATE UNIQUE INDEX uq_payments_reference ON payments (reference) WHERE reference IS NOT NULL;
GO

CREATE TABLE payment_state_history (
  id          BIGINT IDENTITY(1,1) PRIMARY KEY,
  payment_id  BIGINT         NOT NULL REFERENCES payments(id),
  from_state  NVARCHAR(32)   NULL,
  to_state    NVARCHAR(32)   NOT NULL,
  reason      NVARCHAR(255)  NULL,
  changed_at  DATETIMEOFFSET NOT NULL DEFAULT SYSDATETIMEOFFSET(),
  CONSTRAINT chk_psh_to_state CHECK (to_state IN
    ('INITIATED', 'FUNDS_HELD', 'REJECTED', 'SENT_TO_BILLER', 'COMPLETED', 'FAILED', 'UNKNOWN', 'REFUNDED'))
);
GO

CREATE TABLE idempotency_keys (
  idempotency_key NVARCHAR(128)  NOT NULL PRIMARY KEY,
  user_id         BIGINT         NOT NULL REFERENCES users(id),
  fingerprint     NVARCHAR(512)  NOT NULL,
  payment_id      BIGINT         NULL REFERENCES payments(id),
  response_body   NVARCHAR(MAX)  NULL,
  created_at      DATETIMEOFFSET NOT NULL DEFAULT SYSDATETIMEOFFSET()
);
GO

-- Detects duplicate TopUpNet callbacks (hard case #6)
CREATE TABLE biller_callbacks (
  id           BIGINT IDENTITY(1,1) PRIMARY KEY,
  biller_id    BIGINT         NOT NULL REFERENCES billers(id),
  external_ref NVARCHAR(128)  NOT NULL,
  status       NVARCHAR(32)   NOT NULL,
  received_at  DATETIMEOFFSET NOT NULL DEFAULT SYSDATETIMEOFFSET(),
  CONSTRAINT uq_biller_callback UNIQUE (biller_id, external_ref, status)
);
GO

------------------------------------------------------------------------
-- Audit (FR-25): who, when, what, why
------------------------------------------------------------------------
CREATE TABLE audit_logs (
  id           BIGINT IDENTITY(1,1) PRIMARY KEY,
  actor        NVARCHAR(128)  NOT NULL,
  action       NVARCHAR(64)   NOT NULL,
  target_type  NVARCHAR(64)   NOT NULL,
  target_id    NVARCHAR(64)   NOT NULL,
  amount       DECIMAL(18, 2) NULL,
  reason       NVARCHAR(255)  NULL,
  created_at   DATETIMEOFFSET NOT NULL DEFAULT SYSDATETIMEOFFSET()
);
GO

CREATE INDEX ix_audit_target ON audit_logs (target_type, target_id);
GO

------------------------------------------------------------------------
-- Reconciliation (FR-26)
------------------------------------------------------------------------
CREATE TABLE reconciliation_reports (
  id              BIGINT IDENTITY(1,1) PRIMARY KEY,
  biller_id       BIGINT         NOT NULL REFERENCES billers(id),
  settlement_date DATE           NOT NULL,
  file_name       NVARCHAR(255)  NOT NULL,
  matched_count   INT            NOT NULL DEFAULT 0,
  mismatch_count  INT            NOT NULL DEFAULT 0,
  created_at      DATETIMEOFFSET NOT NULL DEFAULT SYSDATETIMEOFFSET(),
  CONSTRAINT uq_recon_report UNIQUE (biller_id, settlement_date)
);
GO

CREATE TABLE reconciliation_items (
  id               BIGINT IDENTITY(1,1) PRIMARY KEY,
  report_id        BIGINT         NOT NULL REFERENCES reconciliation_reports(id),
  payment_id       BIGINT         NULL REFERENCES payments(id),
  biller_reference NVARCHAR(128)  NULL,
  paylink_state    NVARCHAR(32)   NULL,
  biller_status    NVARCHAR(32)   NULL,
  biller_amount    DECIMAL(18, 2) NULL,
  difference_type  NVARCHAR(32)   NOT NULL,   -- MISSING_AT_BILLER, MISSING_AT_PAYLINK, STATE_MISMATCH, AMOUNT_MISMATCH
  resolved         BIT            NOT NULL DEFAULT 0
);
GO
