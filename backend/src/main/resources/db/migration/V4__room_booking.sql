-- People, rooms and bookings of Room Booking. No row is ever deleted by the app.

-- Lets one rule compare a room's number and overlapping times.
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE app_user (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name varchar(100) NOT NULL CHECK (btrim(name) <> ''),
  email varchar(254) NOT NULL CHECK (btrim(email) <> '' AND email = lower(email)),
  password_hash varchar(255) NOT NULL,
  password_version integer NOT NULL DEFAULT 1,
  role varchar(10) NOT NULL CHECK (role IN ('staff', 'manager')),
  -- For the lock after wrong passwords.
  failed_sign_ins integer NOT NULL DEFAULT 0,
  locked_until timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  switched_off_at timestamptz
);
CREATE UNIQUE INDEX app_user_active_email ON app_user (email) WHERE switched_off_at IS NULL;

CREATE TABLE room (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name varchar(50) NOT NULL CHECK (btrim(name) <> ''),
  size integer NOT NULL CHECK (size >= 1),
  created_at timestamptz NOT NULL DEFAULT now(),
  removed_at timestamptz
);
CREATE UNIQUE INDEX room_name_in_use ON room (lower(name)) WHERE removed_at IS NULL;

CREATE TABLE booking (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  room_id bigint NOT NULL REFERENCES room,
  user_id bigint NOT NULL REFERENCES app_user,
  title varchar(100) NOT NULL CHECK (btrim(title) <> ''),
  starts_at timestamptz NOT NULL,
  ends_at timestamptz NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  cancelled_at timestamptz,
  cancel_reason varchar(20)
    CHECK (cancel_reason IN ('owner', 'manager', 'room_removed', 'account_off')),
  CHECK (ends_at > starts_at AND ends_at <= starts_at + interval '2 hours'),
  CHECK ((cancelled_at IS NULL) = (cancel_reason IS NULL)),
  -- The end doesn't belong to the booking, so one may start when another ends.
  CONSTRAINT booking_no_overlap EXCLUDE USING gist
    (room_id WITH =, tstzrange(starts_at, ends_at) WITH &&) WHERE (cancelled_at IS NULL)
);
CREATE INDEX booking_user_start ON booking (user_id, starts_at);

GRANT SELECT, INSERT, UPDATE ON app_user, room, booking TO ${appUser};
