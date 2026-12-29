BEGIN;

CREATE TABLE affiliates (
    code TEXT PRIMARY KEY,
    payout_phone TEXT NOT NULL,
    balance_etb NUMERIC(12,2) NOT NULL DEFAULT 0,
    total_sales NUMERIC(12,2) NOT NULL DEFAULT 0
);

CREATE TABLE orders (
    tx_ref TEXT PRIMARY KEY,
    device_hash TEXT NOT NULL,
    referral_code TEXT REFERENCES affiliates(code),
    amount_etb NUMERIC(12,2) NOT NULL CHECK (amount_etb = 95),
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'paid', 'failed')),
    provider_ref TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE licenses (
    device_hash TEXT PRIMARY KEY,
    tx_ref TEXT NOT NULL UNIQUE REFERENCES orders(tx_ref),
    token TEXT NOT NULL,
    issued_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE referral_ledger (
    tx_ref TEXT PRIMARY KEY REFERENCES orders(tx_ref),
    referral_code TEXT NOT NULL REFERENCES affiliates(code),
    amount_etb NUMERIC(12,2) NOT NULL DEFAULT 20,
    status TEXT NOT NULL DEFAULT 'held' CHECK (status IN ('held', 'released')),
    held_until TIMESTAMPTZ NOT NULL,
    released_at TIMESTAMPTZ
);

CREATE INDEX orders_status_idx ON orders(status);
CREATE INDEX referral_ledger_code_status_idx ON referral_ledger(referral_code, status);

COMMIT;
