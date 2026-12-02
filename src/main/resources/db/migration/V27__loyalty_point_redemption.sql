ALTER TABLE bookings
    ADD COLUMN requested_points INT NOT NULL DEFAULT 0,
    ADD COLUMN redeemed_points INT NOT NULL DEFAULT 0,
    ADD COLUMN points_discount_amount NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_bookings_points
        CHECK (requested_points >= 0 AND redeemed_points >= 0 AND points_discount_amount >= 0);

CREATE INDEX idx_loyalty_booking ON loyalty_point_transactions (booking_id);
