ALTER TABLE users
    ALTER COLUMN proposal_enabled SET DEFAULT TRUE;

UPDATE users
SET proposal_enabled = TRUE
WHERE NOT proposal_enabled;
