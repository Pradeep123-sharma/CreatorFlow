ALTER TABLE automation_rules
    ADD COLUMN follow_gate_follow_button_title VARCHAR(20) NULL AFTER follow_gate_message,
    ADD COLUMN follow_gate_done_button_title VARCHAR(20) NULL AFTER follow_gate_follow_button_title;

ALTER TABLE follow_gate_sessions
    ADD COLUMN follow_button_title VARCHAR(20) NULL AFTER ig_username,
    ADD COLUMN done_button_title VARCHAR(20) NULL AFTER follow_button_title;
