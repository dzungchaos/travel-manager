CREATE TABLE place (
    id               BIGSERIAL PRIMARY KEY,
    trip_id          BIGINT       NOT NULL REFERENCES trip (id) ON DELETE CASCADE,
    name             VARCHAR(200) NOT NULL,
    note             VARCHAR(1000),
    google_maps_url  VARCHAR(1000) NOT NULL,
    created_from     VARCHAR(20)  NOT NULL DEFAULT 'MANUAL',
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_place_created_from CHECK (created_from IN ('MANUAL', 'EXPENSE'))
);

CREATE INDEX idx_place_trip_id ON place (trip_id);
