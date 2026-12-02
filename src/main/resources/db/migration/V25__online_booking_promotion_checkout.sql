ALTER TABLE bookings
    ADD COLUMN entered_promotion_code VARCHAR(50),
    ADD COLUMN online_payment_reference VARCHAR(100),
    ADD COLUMN online_payment_expires_at TIMESTAMPTZ,
    ADD CONSTRAINT chk_bookings_online_payment_fields
        CHECK ((online_payment_reference IS NULL) = (online_payment_expires_at IS NULL));

UPDATE bookings booking
SET entered_promotion_code = promotion.code
FROM promotion_usages promotion_usage
JOIN promotions promotion ON promotion.id = promotion_usage.promotion_id
WHERE booking.id = promotion_usage.booking_id
  AND booking.status = 'PENDING' AND promotion_usage.status = 'RESERVED';

WITH pending_payments AS (
    SELECT DISTINCT ON (booking_id) booking_id, transaction_ref
    FROM payments
    WHERE payment_method = 'VNPAY' AND status = 'PENDING' AND transaction_ref IS NOT NULL
    ORDER BY booking_id, id DESC
)
UPDATE bookings booking
SET online_payment_reference = pending_payment.transaction_ref,
    online_payment_expires_at = booking.expires_at
FROM pending_payments pending_payment
WHERE booking.id = pending_payment.booking_id AND booking.status = 'PENDING' AND booking.expires_at IS NOT NULL;

UPDATE promotions SET application_mode = 'AUTOMATIC' WHERE upper(code) = 'FAMILY6_20';
