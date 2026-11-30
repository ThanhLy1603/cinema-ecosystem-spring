UPDATE promotions SET min_order_amount = 0 WHERE min_order_amount IS NULL;
UPDATE promotions SET used_count = 0 WHERE used_count IS NULL;
UPDATE promotions SET status = 'ACTIVE' WHERE status IS NULL;

ALTER TABLE promotions
    ADD COLUMN apply_scope VARCHAR(20) NOT NULL DEFAULT 'ORDER',
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN updated_at TIMESTAMPTZ,
    ALTER COLUMN min_order_amount SET NOT NULL,
    ALTER COLUMN used_count SET NOT NULL,
    ALTER COLUMN status SET NOT NULL;

ALTER TABLE promotions
    ADD CONSTRAINT chk_promotions_apply_scope CHECK (apply_scope IN ('TICKET', 'FNB', 'ORDER'));

ALTER TABLE promotions
    ADD CONSTRAINT chk_promotions_discount
        CHECK (discount_val > 0 AND (discount_type <> 'PERCENT' OR discount_val <= 100)) NOT VALID;

ALTER TABLE promotions
    ADD CONSTRAINT chk_promotions_period CHECK (end_date > start_date) NOT VALID;

ALTER TABLE promotions
    ADD CONSTRAINT chk_promotions_usage
        CHECK (used_count >= 0 AND (usage_limit IS NULL OR (usage_limit > 0 AND used_count <= usage_limit))) NOT VALID;

ALTER TABLE promotion_usages
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'USED',
    ADD CONSTRAINT chk_promotion_usages_status CHECK (status IN ('RESERVED', 'USED', 'RELEASED'));

CREATE UNIQUE INDEX uq_promotion_usages_active_booking
    ON promotion_usages (booking_id) WHERE status <> 'RELEASED';
