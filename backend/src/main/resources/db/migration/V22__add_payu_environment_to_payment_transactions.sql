ALTER TABLE payment_transactions
    ADD COLUMN payu_environment VARCHAR(16) NULL AFTER provider,
    ADD CONSTRAINT chk_payment_transactions_payu_environment
        CHECK (payu_environment IS NULL OR payu_environment IN ('TEST', 'PRODUCTION'));
