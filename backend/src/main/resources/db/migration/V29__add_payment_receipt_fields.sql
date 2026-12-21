ALTER TABLE payment_transactions
    ADD COLUMN receipt_number VARCHAR(64) NULL AFTER completed_at,
    ADD COLUMN billing_email_snapshot VARCHAR(255) NULL AFTER receipt_number;

UPDATE payment_transactions pt
JOIN users u ON pt.user_id = u.id
SET pt.billing_email_snapshot = u.email
WHERE pt.billing_email_snapshot IS NULL;

UPDATE payment_transactions
SET receipt_number = CONCAT(
    'INF-REC-',
    DATE_FORMAT(COALESCE(completed_at, created_at), '%Y%m%d'),
    '-',
    LPAD(id, 6, '0')
)
WHERE status = 'SUCCEEDED'
  AND receipt_number IS NULL;

ALTER TABLE payment_transactions
    ADD CONSTRAINT uq_payment_transactions_receipt_number UNIQUE (receipt_number);
