ALTER TABLE match_application ALTER COLUMN refund_policy_agreed_at DROP NOT NULL;

DROP INDEX uk_match_proposal_active;
CREATE UNIQUE INDEX uk_match_proposal_active ON match_proposal (match_id, recipient_user_id)
    WHERE status IN ('PENDING', 'REJECTED');
