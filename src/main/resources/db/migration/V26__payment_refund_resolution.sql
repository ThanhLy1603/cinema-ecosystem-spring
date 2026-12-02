ALTER TABLE payments
    ADD COLUMN refunded_at TIMESTAMPTZ,
    ADD COLUMN refunded_by_user_id BIGINT REFERENCES users(id),
    ADD COLUMN refund_reason VARCHAR(500);
