CREATE TABLE orders (
    id          UUID         PRIMARY KEY,
    item        VARCHAR(100) NOT NULL,
    qty         INTEGER      NOT NULL CHECK (qty > 0),
    status      VARCHAR(20)  NOT NULL,
    attempts    INTEGER      NOT NULL DEFAULT 0,
    last_error  VARCHAR(500),
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_orders_created_at ON orders (created_at DESC);
