ALTER TABLE economic_activities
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

ALTER TABLE economic_activities
    ADD CONSTRAINT fk_economic_activities_source
        FOREIGN KEY (source_id) REFERENCES sources (id),

    ADD CONSTRAINT fk_economic_activities_created_by
        FOREIGN KEY (created_by) REFERENCES users (id),

    ADD CONSTRAINT fk_economic_activities_reviewed_by
        FOREIGN KEY (reviewed_by) REFERENCES users (id),

    ADD CONSTRAINT chk_economic_activities_version
        CHECK (version >= 0),

    ADD CONSTRAINT chk_economic_activities_managed_fields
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

    ADD CONSTRAINT chk_economic_activities_review_state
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

CREATE INDEX idx_economic_activities_visibility
    ON economic_activities (
        village_id,
        workflow_managed,
        verification_status,
        id
    );

CREATE INDEX idx_economic_activities_creator_village
    ON economic_activities (created_by, village_id);

CREATE INDEX idx_economic_activities_source
    ON economic_activities (source_id);

CREATE INDEX idx_economic_activities_village_type
    ON economic_activities (village_id, activity_type);