CREATE TABLE sms_otp_challenges (
    id UUID PRIMARY KEY,
    phone_e164 VARCHAR(16) NOT NULL,
    code_hash VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    attempts SMALLINT NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 5),
    CHECK (expires_at > created_at)
);

CREATE INDEX sms_otp_challenges_phone_created_idx ON sms_otp_challenges(phone_e164, created_at DESC);
