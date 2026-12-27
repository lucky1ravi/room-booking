-- Rooms say whether they have a video screen, and a booking may be up to 3 hours.

-- Rooms that exist start with no screen.
ALTER TABLE room ADD COLUMN has_screen boolean NOT NULL DEFAULT false;

-- booking_check is the name PostgreSQL gave V4's rule for the length. The database doesn't know a
-- person's role, so the app holds staff to 2 hours.
ALTER TABLE booking
  DROP CONSTRAINT booking_check,
  ADD CONSTRAINT booking_length
    CHECK (ends_at > starts_at AND ends_at <= starts_at + interval '3 hours');
