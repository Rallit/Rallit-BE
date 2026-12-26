UPDATE match_application
SET closed_at = COALESCE(canceled_at, updated_at)
WHERE status IN ('REJECTED', 'CANCELED', 'EXPIRED') AND closed_at IS NULL;

ALTER TABLE match_application
    ADD CONSTRAINT ck_match_application_closed_at
        CHECK ((status IN ('REJECTED', 'CANCELED', 'EXPIRED')) = (closed_at IS NOT NULL));
