CREATE TABLE settlement_payment (
    id             BIGSERIAL PRIMARY KEY,
    trip_id        BIGINT         NOT NULL REFERENCES trip (id) ON DELETE CASCADE,
    from_user_id   BIGINT         NOT NULL,
    to_user_id     BIGINT         NOT NULL,
    amount         NUMERIC(19, 2) NOT NULL,
    confirmed_at   TIMESTAMPTZ    NOT NULL DEFAULT now()
);

CREATE INDEX idx_settlement_payment_trip_id ON settlement_payment (trip_id);
