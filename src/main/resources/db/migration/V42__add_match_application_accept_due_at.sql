ALTER TABLE match_application
    ADD COLUMN accept_due_at TIMESTAMP(6) WITH TIME ZONE;

UPDATE match_application a
SET accept_due_at = LEAST(a.created_at + INTERVAL '24 hours', s.starts_at - INTERVAL '1 hour')
FROM match m
JOIN court_slot s ON s.id = m.court_slot_id
WHERE m.id = a.match_id;

ALTER TABLE match_application
    ALTER COLUMN accept_due_at SET NOT NULL;

CREATE INDEX idx_match_application_pending_accept_due_at ON match_application (accept_due_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_match_application_payment_pending_payment_due_at ON match_application (payment_due_at)
    WHERE status = 'PAYMENT_PENDING';
