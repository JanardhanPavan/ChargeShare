CREATE TABLE user_refresh_tokens (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES user_sessions(id) ON DELETE CASCADE,
    token_hash CHAR(64) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    replaced_by_id UUID REFERENCES user_refresh_tokens(id),
    CHECK (expires_at > created_at),
    CHECK (replaced_by_id IS NULL OR used_at IS NOT NULL)
);

CREATE INDEX user_refresh_tokens_session_created_idx ON user_refresh_tokens(session_id, created_at DESC);
