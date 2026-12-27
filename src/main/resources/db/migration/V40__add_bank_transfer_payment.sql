ALTER TABLE match_application
    ADD COLUMN payer_name VARCHAR(20),
    ADD COLUMN payer_phone VARCHAR(11),
    ADD COLUMN depositor_name VARCHAR(20),
    ADD COLUMN payment_agreed_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN payment_reported_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN payment_confirmed_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN payment_confirmed_by_user_id BIGINT REFERENCES users (id);

DROP INDEX uk_match_application_active;

CREATE UNIQUE INDEX uk_match_application_active ON match_application (match_id, applicant_user_id)
    WHERE status IN ('PENDING', 'PAYMENT_PENDING', 'PAYMENT_REPORTED', 'CONFIRMED');
