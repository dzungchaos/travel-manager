CREATE TABLE expense_split (
    id          BIGSERIAL PRIMARY KEY,
    expense_id  BIGINT        NOT NULL REFERENCES expense (id) ON DELETE CASCADE,
    user_id     BIGINT        NOT NULL,
    amount      NUMERIC(18,2) NOT NULL CHECK (amount > 0),
    CONSTRAINT uq_expense_split UNIQUE (expense_id, user_id)
);

CREATE INDEX idx_expense_split_expense_id ON expense_split (expense_id);
CREATE INDEX idx_expense_split_user_id ON expense_split (user_id);
