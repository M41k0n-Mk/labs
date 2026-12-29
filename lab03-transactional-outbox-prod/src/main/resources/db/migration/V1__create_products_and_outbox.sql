-- Tabela de domínio com coluna version para optimistic locking (evita lost updates concorrentes).
CREATE TABLE products (
    product_id VARCHAR(64) PRIMARY KEY,
    price_cents BIGINT NOT NULL CHECK (price_cents >= 0),
    version BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Tabela de Outbox na mesma transação do agregado: elimina o dual-write entre DB e broker.
CREATE TABLE outbox_events (
    event_id VARCHAR(64) PRIMARY KEY,
    aggregate_id VARCHAR(64) NOT NULL,
    aggregate_version BIGINT NOT NULL,
    payload_json TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at TIMESTAMPTZ
);

-- Índice parcial para o relay drenar eventos PENDING com SKIP LOCKED sem varrer tabela inteira.
CREATE INDEX idx_outbox_pending_created ON outbox_events (created_at) WHERE status = 'PENDING';
