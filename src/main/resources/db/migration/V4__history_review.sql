ALTER TABLE history_entries
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN workflow_managed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN reviewed_by BIGINT,
    ADD COLUMN reviewed_at TIMESTAMPTZ,
    ADD COLUMN decision_reason TEXT;

ALTER TABLE history_entries
    ADD CONSTRAINT fk_history_entries_reviewed_by
        FOREIGN KEY (reviewed_by) REFERENCES users (id),

    ADD CONSTRAINT chk_history_entries_version
        CHECK (version >= 0),

    ADD CONSTRAINT chk_history_entries_managed_identity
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

    ADD CONSTRAINT chk_history_entries_review
        CHECK (
            NOT workflow_managed
            OR (
                (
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
            )
        );

CREATE INDEX idx_history_entries_visibility
    ON history_entries (
        village_id,
        workflow_managed,
        verification_status,
        id
    );

CREATE INDEX idx_history_entries_creator
    ON history_entries (created_by, village_id);