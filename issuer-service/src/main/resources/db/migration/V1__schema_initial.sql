-- Schéma initial de issuer_db. Compatible PostgreSQL (production) et H2 en mode PostgreSQL (tests).
-- Tous les montants sont des entiers en centimes (BIGINT), jamais de décimaux.

CREATE SEQUENCE card_number_seq START WITH 100000000 INCREMENT BY 1;

CREATE TABLE holder (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL,
    full_name   VARCHAR(200) NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_holder_user UNIQUE (user_id)
);

CREATE TABLE account (
    id              UUID PRIMARY KEY,
    holder_id       UUID NOT NULL REFERENCES holder (id),
    kind            VARCHAR(10) NOT NULL,
    currency        VARCHAR(3) NOT NULL,
    balance_cents   BIGINT NOT NULL,
    reserved_cents  BIGINT NOT NULL,
    version         BIGINT NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_account_kind CHECK (kind IN ('MAIN', 'PREPAID')),
    CONSTRAINT ck_account_balance CHECK (balance_cents >= 0),
    CONSTRAINT ck_account_reserved CHECK (reserved_cents >= 0),
    -- Le solde disponible ne peut jamais être négatif : dernier rempart si le verrou était oublié.
    CONSTRAINT ck_account_available CHECK (balance_cents - reserved_cents >= 0)
);
CREATE INDEX ix_account_holder ON account (holder_id);

CREATE TABLE card (
    id                UUID PRIMARY KEY,
    holder_id         UUID NOT NULL REFERENCES holder (id),
    account_id        UUID NOT NULL REFERENCES account (id),
    parent_card_id    UUID NULL REFERENCES card (id),
    type              VARCHAR(10) NOT NULL,
    status            VARCHAR(10) NOT NULL,
    pan_hash          VARCHAR(64) NOT NULL,
    pan_encrypted     VARCHAR(512) NOT NULL,
    bin               VARCHAR(6) NOT NULL,
    last4             VARCHAR(4) NOT NULL,
    expiry_month      INTEGER NOT NULL,
    expiry_year       INTEGER NOT NULL,
    valid_until       TIMESTAMP WITH TIME ZONE NULL,
    single_use        BOOLEAN NOT NULL,
    max_amount_cents  BIGINT NULL,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_card_pan_hash UNIQUE (pan_hash),
    CONSTRAINT ck_card_type CHECK (type IN ('CLASSIC', 'PREPAID', 'VIRTUAL')),
    CONSTRAINT ck_card_status CHECK (status IN ('INACTIVE', 'ACTIVE', 'BLOCKED', 'EXPIRED', 'CLOSED')),
    -- Une carte virtuelle a toujours une carte mère et une date de fin.
    CONSTRAINT ck_card_virtual CHECK (type <> 'VIRTUAL' OR (parent_card_id IS NOT NULL AND valid_until IS NOT NULL))
);
CREATE INDEX ix_card_holder ON card (holder_id);
CREATE INDEX ix_card_account ON card (account_id);

CREATE TABLE card_limit (
    card_id               UUID PRIMARY KEY REFERENCES card (id),
    per_tx_cents          BIGINT NOT NULL,
    daily_cents           BIGINT NOT NULL,
    monthly_cents         BIGINT NOT NULL,
    per_tx_ceiling_cents  BIGINT NOT NULL,
    daily_ceiling_cents   BIGINT NOT NULL,
    monthly_ceiling_cents BIGINT NOT NULL,
    CONSTRAINT ck_limit_positive CHECK (per_tx_cents > 0 AND daily_cents > 0 AND monthly_cents > 0),
    CONSTRAINT ck_limit_ceiling CHECK (per_tx_cents <= per_tx_ceiling_cents
        AND daily_cents <= daily_ceiling_cents AND monthly_cents <= monthly_ceiling_cents)
);

-- transaction_id est la clé primaire : c'est la clé d'idempotence (identifiant généré par l'équipe A).
CREATE TABLE payment_authorization (
    transaction_id     UUID PRIMARY KEY,
    card_id            UUID NULL REFERENCES card (id),
    account_id         UUID NULL REFERENCES account (id),
    merchant_id        UUID NULL,
    merchant_country   VARCHAR(2) NULL,
    amount_cents       BIGINT NOT NULL,
    currency           VARCHAR(3) NOT NULL,
    channel            VARCHAR(10) NOT NULL,
    status             VARCHAR(12) NOT NULL,
    decline_code       VARCHAR(30) NULL,
    authorization_code VARCHAR(6) NULL,
    fingerprint        VARCHAR(64) NOT NULL,
    held_cents         BIGINT NOT NULL,
    captured_cents     BIGINT NOT NULL,
    refunded_cents     BIGINT NOT NULL,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at         TIMESTAMP WITH TIME ZONE NULL,
    version            BIGINT NOT NULL,
    CONSTRAINT ck_pa_status CHECK (status IN ('EN_ATTENTE', 'AUTORISEE', 'REFUSEE', 'ANNULEE', 'CAPTUREE', 'REMBOURSEE')),
    CONSTRAINT ck_pa_refund CHECK (refunded_cents <= captured_cents)
);
CREATE INDEX ix_pa_card_created ON payment_authorization (card_id, created_at);
CREATE INDEX ix_pa_status ON payment_authorization (status);

CREATE TABLE otp_challenge (
    transaction_id  UUID PRIMARY KEY REFERENCES payment_authorization (transaction_id),
    code_hash       VARCHAR(64) NOT NULL,
    expires_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    attempts        INTEGER NOT NULL
);

CREATE TABLE refund (
    refund_id       UUID PRIMARY KEY,
    transaction_id  UUID NOT NULL REFERENCES payment_authorization (transaction_id),
    amount_cents    BIGINT NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_refund_amount CHECK (amount_cents > 0)
);

-- Journal comptable en ajout seul : on n'y modifie ni ne supprime jamais une ligne.
-- Invariants : balance_cents d'un compte = somme(balance_delta_cents), reserved_cents = somme(reserved_delta_cents).
CREATE TABLE ledger_entry (
    id                   UUID PRIMARY KEY,
    account_id           UUID NOT NULL REFERENCES account (id),
    transaction_id       UUID NULL,
    ref_id               UUID NOT NULL,
    type                 VARCHAR(10) NOT NULL,
    amount_cents         BIGINT NOT NULL,
    balance_delta_cents  BIGINT NOT NULL,
    reserved_delta_cents BIGINT NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_ledger_type CHECK (type IN ('DEPOSIT', 'TOPUP', 'HOLD', 'RELEASE', 'CAPTURE', 'REFUND')),
    -- Rejouer une même opération n'écrit jamais deux fois la même ligne.
    CONSTRAINT uq_ledger_ref UNIQUE (ref_id, type, account_id)
);
CREATE INDEX ix_ledger_account_created ON ledger_entry (account_id, created_at);
CREATE INDEX ix_ledger_created ON ledger_entry (created_at);

CREATE TABLE wallet_token (
    id          UUID PRIMARY KEY,
    card_id     UUID NOT NULL REFERENCES card (id),
    status      VARCHAR(10) NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_wallet_status CHECK (status IN ('ACTIVE', 'REVOKED'))
);
CREATE INDEX ix_wallet_card ON wallet_token (card_id);
