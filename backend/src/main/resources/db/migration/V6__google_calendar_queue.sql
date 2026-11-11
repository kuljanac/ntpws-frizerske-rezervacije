ALTER TABLE appointments ADD COLUMN calendar_event_key UUID NOT NULL DEFAULT gen_random_uuid();

CREATE TABLE google_calendar_queue (
    appointment_id BIGINT PRIMARY KEY REFERENCES appointments(id) ON DELETE CASCADE,
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX google_calendar_queue_due_idx ON google_calendar_queue (next_attempt_at, appointment_id);

CREATE FUNCTION enqueue_google_calendar_sync() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO google_calendar_queue (appointment_id) VALUES (NEW.id)
    ON CONFLICT (appointment_id) DO UPDATE SET attempts = 0, next_attempt_at = now();
    RETURN NEW;
END;
$$;

CREATE TRIGGER appointments_google_calendar_sync
AFTER INSERT OR UPDATE OF starts_at, ends_at, status ON appointments
FOR EACH ROW EXECUTE FUNCTION enqueue_google_calendar_sync();
