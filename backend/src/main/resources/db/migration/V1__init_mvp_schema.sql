-- 1. app_user (用户表)
CREATE TABLE app_user (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username      VARCHAR(64)  NOT NULL,
    nickname      VARCHAR(64)  NOT NULL,
    password_hash VARCHAR(255) NULL,
    phone         VARCHAR(32)  NULL,
    email         VARCHAR(128) NULL,
    avatar_url    VARCHAR(500) NULL,
    base_currency VARCHAR(8)   NOT NULL DEFAULT 'CNY',
    timezone      VARCHAR(64)  NOT NULL DEFAULT 'Asia/Shanghai',
    status        TINYINT      NOT NULL DEFAULT 1,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted       TINYINT      NOT NULL DEFAULT 0,
    CONSTRAINT uk_app_user_username UNIQUE (username),
    CONSTRAINT uk_app_user_phone UNIQUE (phone)
);

-- 2. app_refresh_token (刷新令牌表)
CREATE TABLE app_refresh_token (
    id         BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT       NOT NULL,
    token_hash VARCHAR(128) NOT NULL,
    expires_at DATETIME     NOT NULL,
    revoked    TINYINT      NOT NULL DEFAULT 0,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_app_refresh_token_hash UNIQUE (token_hash)
);
CREATE INDEX idx_app_refresh_token_user ON app_refresh_token (user_id, revoked);

-- 3. app_book (账本表)
CREATE TABLE app_book (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    book_name     VARCHAR(100) NOT NULL,
    book_type     VARCHAR(20)  NOT NULL DEFAULT 'PERSONAL',
    owner_user_id BIGINT       NOT NULL,
    base_currency VARCHAR(8)   NOT NULL DEFAULT 'CNY',
    description   VARCHAR(500) NULL,
    is_default    TINYINT      NOT NULL DEFAULT 0,
    status        TINYINT      NOT NULL DEFAULT 1,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted       TINYINT      NOT NULL DEFAULT 0
);
CREATE INDEX idx_app_book_owner ON app_book (owner_user_id, deleted);

-- 4. app_book_member (账本成员与权限表)
CREATE TABLE app_book_member (
    id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    book_id    BIGINT      NOT NULL,
    user_id    BIGINT      NOT NULL,
    role       VARCHAR(20) NOT NULL DEFAULT 'OWNER',
    status     TINYINT     NOT NULL DEFAULT 1,
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_app_book_member UNIQUE (book_id, user_id)
);
CREATE INDEX idx_app_book_member_user ON app_book_member (user_id, status);

-- 5. app_account (资金账户表)
CREATE TABLE app_account (
    id              BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    book_id         BIGINT        NOT NULL,
    account_name    VARCHAR(100)  NOT NULL,
    account_type    VARCHAR(30)   NOT NULL,
    currency_code   VARCHAR(8)    NOT NULL DEFAULT 'CNY',
    initial_balance DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    current_balance DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    version         INT           NOT NULL DEFAULT 0,
    icon            VARCHAR(100)  NULL,
    color           VARCHAR(20)   NULL,
    is_default      TINYINT       NOT NULL DEFAULT 0,
    is_hidden       TINYINT       NOT NULL DEFAULT 0,
    status          TINYINT       NOT NULL DEFAULT 1,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         TINYINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_app_account_book ON app_account (book_id, deleted, status);

-- 6. app_category (收支分类表)
CREATE TABLE app_category (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    book_id       BIGINT       NOT NULL,
    parent_id     BIGINT       NOT NULL DEFAULT 0,
    category_name VARCHAR(100) NOT NULL,
    category_type VARCHAR(20)  NOT NULL,
    icon          VARCHAR(100) NULL,
    color         VARCHAR(20)  NULL,
    sort_no       INT          NOT NULL DEFAULT 0,
    is_default    TINYINT      NOT NULL DEFAULT 0,
    status        TINYINT      NOT NULL DEFAULT 1,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted       TINYINT      NOT NULL DEFAULT 0
);
CREATE INDEX idx_app_category_book_type ON app_category (book_id, category_type, deleted);
CREATE INDEX idx_app_category_parent ON app_category (parent_id);

-- 7. app_transaction (交易主表)
CREATE TABLE app_transaction (
    id               BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    transaction_no   VARCHAR(64)   NOT NULL,
    book_id          BIGINT        NOT NULL,
    user_id          BIGINT        NOT NULL,
    transaction_type VARCHAR(30)   NOT NULL,
    category_id      BIGINT        NULL,
    account_id       BIGINT        NULL,
    amount           DECIMAL(18,2) NOT NULL,
    currency_code    VARCHAR(8)    NOT NULL DEFAULT 'CNY',
    transaction_date DATETIME      NOT NULL,
    merchant         VARCHAR(200)  NULL,
    remark           VARCHAR(500)  NULL,
    source_type      VARCHAR(30)   NOT NULL DEFAULT 'MANUAL',
    source_id        BIGINT        NULL,
    status           VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE',
    created_at       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted          TINYINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_app_transaction_no UNIQUE (transaction_no)
);
CREATE INDEX idx_app_tx_book_date ON app_transaction (book_id, transaction_date, id);
CREATE INDEX idx_app_tx_book_type_date ON app_transaction (book_id, transaction_type, transaction_date);
CREATE INDEX idx_app_tx_account_date ON app_transaction (account_id, transaction_date);
CREATE INDEX idx_app_tx_category_date ON app_transaction (category_id, transaction_date);
CREATE INDEX idx_app_tx_user_date ON app_transaction (user_id, transaction_date);

-- 8. app_transfer (转账关联表)
CREATE TABLE app_transfer (
    id              BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    transaction_id  BIGINT        NOT NULL,
    book_id         BIGINT        NOT NULL,
    from_account_id BIGINT        NOT NULL,
    to_account_id   BIGINT        NOT NULL,
    amount          DECIMAL(18,2) NOT NULL,
    fee_amount      DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_app_transfer_tx UNIQUE (transaction_id)
);
CREATE INDEX idx_app_transfer_book ON app_transfer (book_id);
CREATE INDEX idx_app_transfer_from ON app_transfer (from_account_id);
CREATE INDEX idx_app_transfer_to ON app_transfer (to_account_id);

-- 9. app_account_ledger (只追加账户资金流水表)
CREATE TABLE app_account_ledger (
    id             BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    book_id        BIGINT        NOT NULL,
    account_id     BIGINT        NOT NULL,
    transaction_id BIGINT        NULL,
    ledger_type    VARCHAR(30)   NOT NULL,
    direction      VARCHAR(10)   NOT NULL,
    amount         DECIMAL(18,2) NOT NULL,
    currency_code  VARCHAR(8)    NOT NULL DEFAULT 'CNY',
    balance_before DECIMAL(18,2) NOT NULL,
    balance_after  DECIMAL(18,2) NOT NULL,
    remark         VARCHAR(500)  NULL,
    created_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_app_ledger_account_created ON app_account_ledger (account_id, created_at, id);
CREATE INDEX idx_app_ledger_tx ON app_account_ledger (transaction_id);
CREATE INDEX idx_app_ledger_book_account ON app_account_ledger (book_id, account_id);

-- 10. app_operation_log (操作审计日志表)
CREATE TABLE app_operation_log (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    book_id         BIGINT       NOT NULL,
    user_id         BIGINT       NOT NULL,
    target_type     VARCHAR(40)  NOT NULL,
    target_id       BIGINT       NOT NULL,
    action          VARCHAR(40)  NOT NULL,
    before_snapshot TEXT         NULL,
    after_snapshot  TEXT         NULL,
    reason          VARCHAR(500) NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_app_oplog_target ON app_operation_log (target_type, target_id, created_at);
CREATE INDEX idx_app_oplog_book ON app_operation_log (book_id, created_at);

-- 11. app_idempotency_key (写请求幂等表)
CREATE TABLE app_idempotency_key (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id         BIGINT       NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_path    VARCHAR(200) NOT NULL,
    response_status INT          NOT NULL,
    response_body   TEXT         NOT NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_app_idem_user_key UNIQUE (user_id, idempotency_key)
);

-- 12. app_user_oauth (第三方账号绑定表)
CREATE TABLE app_user_oauth (
    id         BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT       NOT NULL,
    provider   VARCHAR(32)  NOT NULL,
    open_id    VARCHAR(128) NOT NULL,
    union_id   VARCHAR(128) NULL,
    nickname   VARCHAR(64)  NULL,
    avatar_url VARCHAR(500) NULL,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_app_user_oauth_provider_open UNIQUE (provider, open_id)
);
CREATE INDEX idx_app_user_oauth_user ON app_user_oauth (user_id);

-- 13. app_sms_code (短信验证码表)
CREATE TABLE app_sms_code (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    phone         VARCHAR(32)  NOT NULL,
    scene         VARCHAR(20)  NOT NULL,
    code_hash     VARCHAR(128) NOT NULL,
    expires_at    DATETIME     NOT NULL,
    used          TINYINT      NOT NULL DEFAULT 0,
    attempt_count INT          NOT NULL DEFAULT 0,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_app_sms_code_phone_scene ON app_sms_code (phone, scene, created_at);
