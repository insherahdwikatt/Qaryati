ALTER TABLE facilities
    ADD COLUMN source_id BIGINT,
    ADD COLUMN created_by BIGINT,
    ADD COLUMN verification_status VARCHAR,
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN workflow_managed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN reviewed_by BIGINT,
    ADD COLUMN reviewed_at TIMESTAMPTZ,
    ADD COLUMN decision_reason TEXT;

ALTER TABLE facilities
    ADD CONSTRAINT fk_facilities_source
        FOREIGN KEY (source_id) REFERENCES sources (id),

    ADD CONSTRAINT fk_facilities_created_by
        FOREIGN KEY (created_by) REFERENCES users (id),

    ADD CONSTRAINT fk_facilities_reviewed_by
        FOREIGN KEY (reviewed_by) REFERENCES users (id),

    ADD CONSTRAINT chk_facilities_version
        CHECK (version >= 0),

    ADD CONSTRAINT chk_facilities_managed_fields
        CHECK (
            NOT workflow_managed
            OR (
                created_by IS NOT NULL
                AND source_id IS NOT NULL
                AND verification_status IS NOT NULL
                AND verification_status IN (
                    'PENDING', 'APPROVED', 'REJECTED'
                )
            )
        ),

    ADD CONSTRAINT chk_facilities_review_state
        CHECK (
            NOT workflow_managed
            OR (
                verification_status = 'PENDING'
                AND reviewed_by IS NULL
                AND reviewed_at IS NULL
                AND decision_reason IS NULL
            )
            OR (
                verification_status IN ('APPROVED', 'REJECTED')
                AND reviewed_by IS NOT NULL
                AND reviewed_at IS NOT NULL
                AND reviewed_by <> created_by
                AND (
                    verification_status = 'APPROVED'
                    OR (
                        decision_reason IS NOT NULL
                        AND BTRIM(decision_reason) <> ''
                    )
                )
            )
        );

CREATE INDEX idx_facilities_visibility
    ON facilities (
        village_id,
        workflow_managed,
        verification_status,
        id
    );

CREATE INDEX idx_facilities_creator_village
    ON facilities (created_by, village_id);

CREATE INDEX idx_facilities_source
    ON facilities (source_id);

CREATE INDEX idx_facilities_village_type
    ON facilities (village_id, facility_type);