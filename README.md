# Room Booking

A small web app for an office to book meeting rooms. Staff see the rooms for a day, book one and cancel their own bookings. An office manager also adds and removes rooms, looks after accounts and can cancel any booking. It is a test app: put only made-up data in it. Spring Boot, React and PostgreSQL.

## Run it on your computer

You need Docker.

1. Copy `.env.example` to `.env` and fill it in. `FIRST_ADMIN_EMAIL` and `FIRST_ADMIN_PASSWORD` (at least 8 characters) make the first office manager.
2. `docker compose up --build`
3. Open http://localhost:8080 and sign in with the manager's email and password.

The app doesn't ask you to change that first password. To change it, open **People** and choose **Set password** on your own account. Do this soon: the settings are used only once, and nobody else can set the manager's password in the app.

## The office's rules

- Three rooms to start with: Neem (4 people), Tulsi (8) and Banyan (20). The size is information only.
- A room can be marked as having a video screen. No room has the mark until the office manager sets it under **Manage rooms**. On **Rooms**, anyone signed in can tick **Only rooms with a screen**.
- Bookings are in steps of 30 minutes between 08:00 and 20:00, India time, on any day of the week: today (times not yet started) and the next 14 days.
- One booking is at most 2 hours, or 3 hours for the office manager. One person has at most 3 bookings still to come, and this applies to the office manager too.
- Two bookings of one room never overlap.
- A booking can be cancelled until it starts.
- Today's bookings, with the name of the person who booked and the title, can also be read by Bench Tracker. The Book dialog says so.

## Calls from Bench Tracker

Bench Tracker's server reads today's bookings with `GET /api/apps/bookings/today` and the header `Authorization: Bearer <key>`. The answer has the room, start, end, title and booker's name of each booking of today (India time) that isn't cancelled.

The key is the setting `APPS_BENCHTRACKER_KEY`: 32 or more visible characters without spaces, such as the output of `openssl rand -hex 32`, and the same value in both apps. On your own computer, add the line `APPS_BENCHTRACKER_KEY=` with the key to `.env` (`.env.example` doesn't list it). It is read when the app starts. Without a usable key the app works as usual and refuses every such call.

Calls are recorded in the database table `app_call`: time, app (`benchtracker` or `unknown`) and result (`answered`, `refused` or `failed`), without names, titles or keys. At most 100 entries a day are written for unknown callers. Entries older than one year are deleted by the app.

## Test it

```
mvn -f backend/pom.xml test          # needs Java 21; must not run as root
cd frontend && npm ci && npm test    # needs Node 22
```

The pipeline also starts the whole product and opens it in a browser (`e2e/`), and runs a small load test against the targets in `e2e/targets.json`. A browser journey through Room Booking's screens, with its accessibility check, is not written yet: the old one is skipped. `e2e/tour.mjs` photographs every screen in the menu with made-up records (`e2e/tour-data.mjs`), so that a person sees a change before approving it.

## What is protected, and how

| Risk | What stops it |
| --- | --- |
| A stolen or guessed password | 8 characters or more, a 15-minute lock after five wrong tries, and at most 30 sign-in tries a minute from one address |
| A forgotten password | The office manager sets a new one, which ends that person's sessions |
| Someone who has left | The office manager switches the account off, which ends its sessions and cancels its bookings to come |
| Two bookings of a room at once | The database refuses bookings that overlap |
| The app deleting people, rooms or bookings | The app's login may not delete them, and the app refuses to start with a superuser or the owner of the tables |
| A forged request from another site | Anti-forgery value, and cookies that stay on this site |
| A stranger reading bookings through the call for other apps | Only the app's key opens it, not a sign-in; the key opens nothing else |
| A script planted in a page | Strict content security policy |
| An update that breaks or loses data | A test runs the database changes one at a time on a database with rows in it |
| Secrets in the code | All come from settings. There is no default password |

## Put it on AWS

`infra/` describes what the product needs there, and `.github/workflows/release.yml` releases it when a person asks. Read [`infra/README.md`](infra/README.md) first: it says what it costs each month.

## Before real users

- Serve it over HTTPS only, and leave `COOKIE_SECURE` at its default.
- Keep the passwords in a secrets store.
- Put a rate limit in front of it. The AWS setup in `infra/` has one.
- Try restoring a backup of the database.
- Have people test its security.
- Decide how long data is kept. So far only the record of calls from other apps has a period: one year.

## Not there yet

People can't change their own password. No email is sent. A switched-off account can't be switched on again, and a room's name or size can't be changed. If the only office manager forgets the password, someone with access to the database has to help.
