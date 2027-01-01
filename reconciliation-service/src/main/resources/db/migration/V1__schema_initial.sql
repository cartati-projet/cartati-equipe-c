-- Schéma initial de reconciliation_db. Compatible PostgreSQL (production) et H2 en mode PostgreSQL (tests).
-- Tous les montants sont des entiers en centimes (BIGINT). Aucun numéro de carte complet n'est stocké : le fichier
-- de compensation n'en contient pas (numéro masqué), et ce service refuse un fichier qui en contiendrait un.

CREATE TABLE clearing_batch (
    batch_id             UUID PRIMARY KEY,
    business_date        DATE NOT NULL,
    item_count           INTEGER NOT NULL,
    capture_total_cents  BIGINT NOT NULL,
    refund_total_cents   BIGINT NOT NULL,
    sha256               VARCHAR(64) NOT NULL,
    generated_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    received_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    status               VARCHAR(12) NOT NULL,
    attempts             INTEGER NOT NULL,
    last_attempt_at      TIMESTAMP WITH TIME ZONE NULL,
    failure_reason       VARCHAR(500) NULL,
    reconciled_at        TIMESTAMP WITH TIME ZONE NULL,
    version              BIGINT NOT NULL,
    CONSTRAINT ck_batch_status CHECK (status IN ('RECEIVED', 'RECONCILING', 'RECONCILED', 'FAILED')),
    CONSTRAINT ck_batch_counts CHECK (item_count >= 0 AND capture_total_cents >= 0 AND refund_total_cents >= 0)
);
CREATE INDEX ix_batch_date ON clearing_batch (business_date);
CREATE INDEX ix_batch_status ON clearing_batch (status);

CREATE TABLE clearing_item (
    id                  BIGSERIAL PRIMARY KEY,
    batch_id            UUID NOT NULL REFERENCES clearing_batch (batch_id),
    line_no             INTEGER NOT NULL,
    transaction_id      UUID NOT NULL,
    authorization_code  VARCHAR(32) NULL,
    type                VARCHAR(8) NOT NULL,
    amount_cents        BIGINT NOT NULL,
    currency            VARCHAR(3) NOT NULL,
    card_masked         VARCHAR(16) NOT NULL,
    merchant_id         UUID NOT NULL,
    status              VARCHAR(16) NOT NULL,
    occurred_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_item_type CHECK (type IN ('CAPTURE', 'REFUND')),
    CONSTRAINT ck_item_amount CHECK (amount_cents > 0)
);
CREATE INDEX ix_item_batch ON clearing_item (batch_id);

CREATE TABLE reconciliation_run (
    id                       UUID PRIMARY KEY,
    batch_id                 UUID NOT NULL REFERENCES clearing_batch (batch_id),
    business_date            DATE NOT NULL,
    started_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    finished_at              TIMESTAMP WITH TIME ZONE NOT NULL,
    clearing_count           INTEGER NOT NULL,
    issuer_count             INTEGER NOT NULL,
    matched_count            INTEGER NOT NULL,
    discrepancy_count        INTEGER NOT NULL,
    clearing_capture_cents   BIGINT NOT NULL,
    clearing_refund_cents    BIGINT NOT NULL,
    issuer_capture_cents     BIGINT NOT NULL,
    issuer_refund_cents      BIGINT NOT NULL
);
CREATE INDEX ix_run_batch ON reconciliation_run (batch_id);

CREATE TABLE discrepancy (
    id                    UUID PRIMARY KEY,
    batch_id              UUID NOT NULL REFERENCES clearing_batch (batch_id),
    run_id                UUID NOT NULL REFERENCES reconciliation_run (id),
    business_date         DATE NOT NULL,
    transaction_id        UUID NOT NULL,
    type                  VARCHAR(8) NOT NULL,
    kind                  VARCHAR(24) NOT NULL,
    clearing_amount_cents BIGINT NULL,
    issuer_amount_cents   BIGINT NULL,
    detail                VARCHAR(500) NOT NULL,
    status                VARCHAR(12) NOT NULL,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    resolved_at           TIMESTAMP WITH TIME ZONE NULL,
    resolved_by           UUID NULL,
    resolution_note       VARCHAR(500) NULL,
    version               BIGINT NOT NULL,
    -- Une même anomalie n'existe qu'une fois par lot : relancer la réconciliation ne la duplique jamais.
    CONSTRAINT uq_discrepancy UNIQUE (batch_id, transaction_id, type, kind),
    CONSTRAINT ck_discrepancy_status CHECK (status IN ('OPEN', 'RESOLVED', 'AUTO_CLEARED'))
);
CREATE INDEX ix_discrepancy_status ON discrepancy (status);
CREATE INDEX ix_discrepancy_date ON discrepancy (business_date);
