ALTER TABLE users ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE follow_gate_receipts (
    event_hash BINARY(32) PRIMARY KEY,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_gate_receipt_created (created_at)
) ENGINE=InnoDB;
