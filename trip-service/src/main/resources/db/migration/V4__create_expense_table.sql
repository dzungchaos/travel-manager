CREATE TABLE expense (
    id          BIGSERIAL PRIMARY KEY,
    trip_id     BIGINT        NOT NULL REFERENCES trip (id) ON DELETE CASCADE,
    title       VARCHAR(200)  NOT NULL,
    amount      NUMERIC(18,2) NOT NULL CHECK (amount > 0),
    currency    CHAR(3)       NOT NULL,
    category    VARCHAR(20)   NOT NULL DEFAULT 'KHAC',
    paid_by     BIGINT        NOT NULL,
    spent_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    place_id    BIGINT REFERENCES place (id) ON DELETE SET NULL,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT chk_expense_category CHECK (category IN
        ('DICH_VU', 'AN_UONG', 'DI_LAI', 'VE_VAO_CONG', 'NOI_O', 'KHAC'))
);

CREATE INDEX idx_expense_trip_id ON expense (trip_id);
CREATE INDEX idx_expense_place_id ON expense (place_id);
CREATE INDEX idx_expense_spent_at ON expense (spent_at);
CREATE INDEX idx_expense_category ON expense (category);
