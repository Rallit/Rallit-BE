UPDATE match SET cancel_reason = NULL WHERE cancel_reason IS NOT NULL;

ALTER TABLE match
    ALTER COLUMN cancel_reason TYPE VARCHAR(30),
    ADD COLUMN cancel_reason_detail VARCHAR(100),
    ADD CONSTRAINT ck_match_cancel_reason CHECK (cancel_reason IN (
        'WEATHER', 'COURT_RESERVATION_CHANGED', 'NOT_ENOUGH_PLAYERS', 'PERSONAL_SCHEDULE_OR_INJURY', 'OTHER')),
    ADD CONSTRAINT ck_match_cancel_reason_detail CHECK (cancel_reason_detail IS NULL OR cancel_reason = 'OTHER');
