ALTER TABLE appointments
    ADD COLUMN manage_token_hash BYTEA,
    ADD COLUMN manage_token_expires_at TIMESTAMPTZ,
    ADD CONSTRAINT valid_appointment_manage_token CHECK (
        (manage_token_hash IS NULL AND manage_token_expires_at IS NULL)
        OR (manage_token_hash IS NOT NULL AND octet_length(manage_token_hash) = 32
            AND manage_token_expires_at IS NOT NULL)
    );

CREATE UNIQUE INDEX appointments_manage_token_idx ON appointments (manage_token_hash)
    WHERE manage_token_hash IS NOT NULL;
