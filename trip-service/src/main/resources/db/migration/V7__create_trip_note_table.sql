CREATE TABLE trip_note (
    id          BIGSERIAL PRIMARY KEY,
    trip_id     BIGINT        NOT NULL REFERENCES trip (id) ON DELETE CASCADE,
    content     VARCHAR(2000) NOT NULL,
    created_by  BIGINT        NOT NULL,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX idx_trip_note_trip_id ON trip_note (trip_id);
