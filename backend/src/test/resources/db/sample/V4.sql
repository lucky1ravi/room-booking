-- Sample rows for UpgradeTest, as the database is after V4. Made-up values only.
INSERT INTO app_user (name, email, password_hash, role)
VALUES ('Sample person', 'sample.person@example.com', 'not-a-real-hash', 'staff');

INSERT INTO room (name, size) VALUES ('Sample room', 2);

INSERT INTO booking (room_id, user_id, title, starts_at, ends_at)
SELECT room.id, app_user.id, 'Sample booking',
       '2026-01-05 09:00+05:30', '2026-01-05 10:00+05:30'
FROM room, app_user;
