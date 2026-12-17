CREATE TABLE notification_log (
    id          BIGINT IDENTITY(1,1) PRIMARY KEY,
    payment_id  UNIQUEIDENTIFIER NOT NULL,
    user_id     UNIQUEIDENTIFIER NOT NULL,
    channel     VARCHAR(5)       NOT NULL,
    body        VARCHAR(500)     NOT NULL,
    status      VARCHAR(12)      NOT NULL,
    attempts    SMALLINT         NOT NULL DEFAULT 0,
    created_at  DATETIME2        NOT NULL DEFAULT SYSUTCDATETIME(),
    updated_at  DATETIME2        NOT NULL DEFAULT SYSUTCDATETIME(),
    CONSTRAINT ck_notification_log_status CHECK (status IN ('PENDING','SENT','UNDELIVERED'))
);
