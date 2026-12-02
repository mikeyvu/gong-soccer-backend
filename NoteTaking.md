# Gong Soccer Backend: Progress Notes

## Done (merged into `main`)
- **PR #1**: Team-scoped membership model; login response now includes memberships.
- **PR #2**: Merged `master` into `main`.
- **PR #3**: Complete-profile endpoint (`POST /api/user/profile`, multipart with avatar upload) and personal balance (`GET /api/user/balance`). Merged 2026-08-31.
- **PR #4**: Top-up requests for players (`POST`/`GET /api/user/top-ups`). Unauthenticated requests return `401`, wrong role `403`.
- **PR #5**: Captain top-up review (`GET /api/captain/top-ups`, approve/reject), team fund balance and team players endpoints.
- **PR #6**: Team setup (one team per user):
  - Signup no longer adds users to team 1: login returns `memberships: []` until they create or join a team.
  - New columns `teams.join_code` (unique, `GS-XXXX`, no look-alike characters) and `teams.location` (max 80). `JoinCodeBackfill` gives existing teams a code on startup.
  - `POST /api/teams` `{ name, location }` (both required, trimmed, max 60 / 80) returns `201` `{ team: { id, name, location, joinCode }, role: "CAPTAIN" }`.
  - `POST /api/teams/join` `{ joinCode }` (any case, `GS-` optional) returns `200` `{ team: { id, name, location }, role: "PLAYER" }`. The join code never goes to players.
  - `GET /api/captain/team` returns `{ id, name, location, joinCode }` (`location` is null for older teams).
  - Errors: `400` validation, `404` unknown code, `409` `{ "reason": "ALREADY_MEMBER" | "ALREADY_IN_A_TEAM" }`.
  - Same token after create or join: roles are re-read from the database on every request.
  - `POST /api/user/top-ups` returns `409` for a user with no team.
  - JWT filter: an expired, invalid or orphaned token now returns `401` (it was an empty `200`). Controller exceptions are no longer swallowed by the filter, so unhandled ones return `500` instead of an empty `200`. `/api/auth/**` skips the token check.
  - After the first deploy: `ALTER TABLE teams ALTER COLUMN join_code SET NOT NULL;`

## In progress
- **Games**, branch `feature/games`. Contract agreed with the frontend (their `docs/backend-api-requirements.md` section 6).
  - Reads (any member): `GET /api/games?status=UPCOMING|CANCELLED` (future games, soonest first) and `GET /api/games/{id}` (404 outside the caller's team). No team → `403`.
  - Captain: `POST /api/captain/games`, `PUT /api/captain/games/{id}`, `POST /api/captain/games/{id}/cancel`.
  - Player actions (captains too): `POST /api/games/{id}/register` and `/withdraw`, returning the caller's new `balance`.
  - History: `GET /api/user/games/history?page&size` (paged, default 20, max 50): played or cancelled games the caller had a spot in. Also returns `playedCount` and `totalCharged` over the whole history, not just the page.
  - Money: the team fund is cash the club holds. A fee only moves money off the player's balance (refunds put it back); the fund doesn't change. Registering needs balance >= fee; promotion from the wait list may go below zero.
  - Rules: the fee is locked once anyone is registered (`409 FEE_LOCKED` only if it actually changes). Lowering `maxPlayers` refunds the last registered and puts them at the top of the wait list; raising it promotes. Cancelling refunds everyone and clears the wait list. Leaving the wait list without ever having a spot deletes the row.
  - `PLAYED` is computed: a scheduled game whose `startsAt` has passed (no job).
  - Every fee and refund is a row in the new `transactions` table (`GAME_FEE`, `GAME_REFUND`). No endpoint yet; phase 6 adds top-ups and expenses.
  - Emails in player and wait lists go to captains only; `feesCollected` too.
  - 409 bodies: `{ "reason": ... }` via the shared `ApiExceptionHandler` (team setup uses it too).

## Next / TODO
- [ ] Per-team time zone from the team's location (games are fixed to `Australia/Sydney` in `GameTime` for now; a team in Germany should see German time). The frontend has a ticket for it.
- [ ] Transaction history endpoint (phase 6): add top-ups (backfill from approved requests) and expenses to `transactions`.
- [ ] Multi-team support: move balance and top-ups to `/api/teams/{teamId}/...` (per-team balance, `top_up_requests.team_id`)
- Payment processing is out of scope; payments are made by bank transfer.

## Dev notes
- The project needs JDK 21+. The shell `JAVA_HOME` points to JDK 17, so run
  `JAVA_HOME="C:/Program Files/Java/jdk-22" ./mvnw compile`.
