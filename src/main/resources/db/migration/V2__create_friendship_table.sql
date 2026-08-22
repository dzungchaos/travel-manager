CREATE TABLE friendship (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    friend_id   BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    status      VARCHAR(20) NOT NULL DEFAULT 'pending',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_friendship_pair UNIQUE (user_id, friend_id),
    CONSTRAINT chk_friendship_status CHECK (status IN ('pending', 'accepted')),
    CONSTRAINT chk_friendship_not_self CHECK (user_id <> friend_id)
);

CREATE INDEX idx_friendship_user_id ON friendship (user_id);
CREATE INDEX idx_friendship_friend_id ON friendship (friend_id);
