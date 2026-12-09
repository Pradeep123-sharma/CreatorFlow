ALTER TABLE instagram_webhook_events
    ADD COLUMN locked_until TIMESTAMP NULL AFTER processed_at,
    ADD COLUMN locked_by VARCHAR(64) NULL AFTER locked_until;

CREATE INDEX idx_webhook_pending_lease_id
    ON instagram_webhook_events (status, locked_until, id);

CREATE INDEX idx_webhook_user_status
    ON instagram_webhook_events (user_id, status);

CREATE INDEX idx_delivery_user_status
    ON message_deliveries (user_id, status);
