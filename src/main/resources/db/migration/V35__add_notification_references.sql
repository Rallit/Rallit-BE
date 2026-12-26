ALTER TABLE notification
    ADD COLUMN match_application_id BIGINT,
    ADD COLUMN match_proposal_id BIGINT,
    ADD CONSTRAINT fk_notification_match_application FOREIGN KEY (match_application_id) REFERENCES match_application (id),
    ADD CONSTRAINT fk_notification_match_proposal FOREIGN KEY (match_proposal_id) REFERENCES match_proposal (id);
