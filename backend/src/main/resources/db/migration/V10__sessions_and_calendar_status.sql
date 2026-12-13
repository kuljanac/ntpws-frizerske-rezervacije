-- Sesijska prijava: povećanje session_version poništava već otvorene sesije
-- (promjena lozinke, deaktivacija računa). updated_at bilježi zadnju izmjenu računa.
ALTER TABLE app_users
    ADD COLUMN session_version INTEGER NOT NULL DEFAULT 0 CHECK (session_version >= 0),
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();

UPDATE app_users SET updated_at = created_at;

CREATE INDEX app_users_role_idx ON app_users (role, active);

-- Rezultat zadnje uspješne sinkronizacije s Google Calendarom. Poveznica dolazi iz
-- polja htmlLink odgovora i prihvaća se samo kao https adresa.
ALTER TABLE appointments
    ADD COLUMN calendar_synced_at TIMESTAMPTZ,
    ADD COLUMN calendar_event_link VARCHAR(500),
    ADD CONSTRAINT calendar_event_link_https CHECK (calendar_event_link LIKE 'https://%');

-- Zadnja pogreška vanjskog servisa prikazuje se administratoru bez osjetljivih detalja.
ALTER TABLE google_calendar_queue
    ADD COLUMN last_error VARCHAR(200),
    ADD COLUMN last_attempt_at TIMESTAMPTZ;
