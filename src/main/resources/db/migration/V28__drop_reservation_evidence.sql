DROP INDEX idx_court_slot_evidence_review_status_created_at;

ALTER TABLE court_slot
    DROP CONSTRAINT ex_court_slot_overlap,
    DROP CONSTRAINT ck_court_slot_evidence_review,
    DROP COLUMN evidence_file_key,
    DROP COLUMN evidence_review_status,
    DROP COLUMN rejection_reason,
    DROP COLUMN reviewed_at;

DELETE FROM image_upload WHERE purpose = 'RESERVATION_EVIDENCE';

ALTER TABLE image_upload
    DROP CONSTRAINT ck_image_upload_purpose,
    ADD CONSTRAINT ck_image_upload_purpose CHECK (purpose IN ('PROFILE', 'COURT', 'RESERVATION_SCAN'));
