ALTER TABLE match
    ADD COLUMN confirmation_type VARCHAR(30),
    ADD CONSTRAINT ck_match_confirmation_type CHECK (confirmation_type IN ('FILLED', 'CURRENT_PLAYERS'));

UPDATE match SET confirmation_type = 'CURRENT_PLAYERS' WHERE confirmed_at IS NOT NULL;

ALTER TABLE match
    ADD CONSTRAINT ck_match_confirmation_type_confirmed_at
        CHECK ((confirmation_type IS NULL) = (confirmed_at IS NULL));
