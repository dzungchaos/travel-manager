CREATE TABLE trip_member (
    id         BIGSERIAL PRIMARY KEY,
    trip_id    BIGINT      NOT NULL REFERENCES trip (id) ON DELETE CASCADE,
    user_id    BIGINT      NOT NULL,
    joined_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_trip_member UNIQUE (trip_id, user_id)
);

CREATE INDEX idx_trip_member_trip_id ON trip_member (trip_id);
CREATE INDEX idx_trip_member_user_id ON trip_member (user_id);
