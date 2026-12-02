ALTER TABLE promotions
    ADD COLUMN application_mode VARCHAR(20) NOT NULL DEFAULT 'CODE',
    ADD COLUMN visibility VARCHAR(20) NOT NULL DEFAULT 'PUBLIC',
    ADD CONSTRAINT chk_promotions_application_mode CHECK (application_mode IN ('CODE', 'AUTOMATIC')),
    ADD CONSTRAINT chk_promotions_visibility CHECK (visibility IN ('PUBLIC', 'PRIVATE'));
