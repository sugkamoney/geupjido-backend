CREATE TABLE worldcup_latest_sixty_round_result (
    anonymous_id UUID PRIMARY KEY,
    result_date  DATE NOT NULL,
    completed_at TIMESTAMPTZ NOT NULL,
    result       JSONB NOT NULL,
    CONSTRAINT worldcup_latest_sixty_round_result_object
        CHECK (jsonb_typeof(result) = 'object')
);
