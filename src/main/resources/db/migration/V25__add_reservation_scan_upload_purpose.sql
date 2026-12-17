ALTER TABLE image_upload
    DROP CONSTRAINT ck_image_upload_purpose,
    ADD CONSTRAINT ck_image_upload_purpose CHECK (purpose IN ('PROFILE', 'COURT', 'RESERVATION_EVIDENCE', 'RESERVATION_SCAN'));
