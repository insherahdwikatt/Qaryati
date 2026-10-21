-- Legacy evidence is retained verbatim and quarantined from public review workflow.
ALTER TABLE population_records
    ADD COLUMN legacy_verification_status VARCHAR,
    ADD COLUMN workflow_managed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN comparison_context VARCHAR(256),
    ADD COLUMN citation_details TEXT,
    ADD COLUMN reviewed_by BIGINT REFERENCES users(id),
    ADD COLUMN reviewed_at TIMESTAMPTZ,
    ADD COLUMN decision_reason TEXT,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN revision INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN supersedes_id BIGINT,
    ADD CONSTRAINT fk_population_records_supersedes FOREIGN KEY (supersedes_id) REFERENCES population_records(id),
    ADD CONSTRAINT uq_population_records_successor UNIQUE (supersedes_id);

UPDATE population_records SET legacy_verification_status = verification_status,
    verification_status = 'LEGACY_UNREVIEWED';

ALTER TABLE population_records ADD CONSTRAINT chk_population_records_workflow CHECK (
    NOT workflow_managed OR (
        verification_status IS NOT NULL AND verification_status IN ('PENDING', 'APPROVED', 'REJECTED')
        AND created_by IS NOT NULL AND reference_year IS NOT NULL
        AND comparison_context IS NOT NULL AND BTRIM(comparison_context) <> ''
        AND version >= 0 AND revision >= 0
        AND ((supersedes_id IS NULL AND revision = 0) OR (supersedes_id IS NOT NULL AND revision > 0))
        AND ((verification_status = 'PENDING' AND reviewed_by IS NULL AND reviewed_at IS NULL AND decision_reason IS NULL)
            OR (verification_status IN ('APPROVED', 'REJECTED') AND reviewed_by IS NOT NULL
                AND reviewed_by <> created_by AND reviewed_at IS NOT NULL
                AND (verification_status <> 'REJECTED' OR (decision_reason IS NOT NULL AND BTRIM(decision_reason) <> ''))))
    )
);

-- NULL date means annual precision; dated observations remain distinct.
CREATE UNIQUE INDEX uq_population_records_claim ON population_records
    (village_id, reference_year, reference_date, source_id, comparison_context, revision)
    NULLS NOT DISTINCT WHERE workflow_managed;
CREATE INDEX idx_population_records_source_id ON population_records(source_id);
