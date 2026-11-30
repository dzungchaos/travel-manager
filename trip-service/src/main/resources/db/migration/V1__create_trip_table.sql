CREATE TABLE trip (
    id                BIGSERIAL PRIMARY KEY,
    name              VARCHAR(200) NOT NULL,
    start_date        DATE         NOT NULL,
    end_date          DATE         NOT NULL,
    default_currency  CHAR(3)      NOT NULL,
    owner_id          BIGINT       NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_trip_dates CHECK (end_date >= start_date)
);

CREATE INDEX idx_trip_owner_id ON trip (owner_id);
CREATE INDEX idx_trip_name ON trip (LOWER(name));
