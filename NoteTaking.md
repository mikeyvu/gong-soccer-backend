# Gong Soccer Backend: Progress Notes

## Done (merged into `main`)
- **PR #1**: Team-scoped membership model; login response now includes memberships.
- **PR #2**: Merged `master` into `main`.
- **PR #3**: Complete-profile endpoint (`POST /api/user/profile`, multipart with avatar upload) and personal balance (`GET /api/user/balance`). Merged 2026-08-31.
- **PR #4**: Top-up requests for players (`POST`/`GET /api/user/top-ups`). Unauthenticated requests return `401`, wrong role `403`.
- **PR #5**: Captain top-up review (`GET /api/captain/top-ups`, approve/reject), team fund balance and team players endpoints.

## In progress
- **Team setup**, branch `feature/team-setup`. One team per user for now.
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

## Next / TODO
- [ ] Multi-team support: move balance and top-ups to `/api/teams/{teamId}/...` (per-team balance, `top_up_requests.team_id`)
- Payment processing is out of scope; payments are made by bank transfer.

## Dev notes
- The project needs JDK 21+. The shell `JAVA_HOME` points to JDK 17, so run
  `JAVA_HOME="C:/Program Files/Java/jdk-22" ./mvnw compile`.

## 2026-10-16
- **PR #5**: Captain side of top-ups and team endpoints, branch `feature/top-up-requests`, commit `25cb10d` (opened 2026-10-16)
  - All of `/api/captain/**` requires `ROLE_CAPTAIN` (`SecurityConfig`)
  - `GET /api/captain/top-ups?status=PENDING&page=0&size=5` returns a page, oldest first (`createdAt`, then `id`): `{ content, page, size, totalElements, totalPages }`
    - Defaults: `status=PENDING`, `page=0`, `size=5`
    - A page past the end returns `200` with `content: []` and the real totals
    - `page < 0` or `size` outside 1–50 returns `400`
    - `PageResponse` is a generic DTO in `common/dto`
  - `POST /api/captain/top-ups/{id}/approve` credits the player's `balance` **and** the captain's team `fund_balance` in one transaction
    - The request row is locked during review, and the balances use atomic SQL increments
    - Returns `409` if the request was already reviewed, `404` if the id is unknown
  - `POST /api/captain/top-ups/{id}/reject` changes no balances
  - Top-up requests now record `reviewed_by` and `reviewed_at`
  - `GET /api/captain/team/fund-balance` returns `{ teamId, fundBalance }` (null becomes 0)
  - `GET /api/captain/team/players` returns `[{ userId, email, fullName, avatarUrl, balance }]`
    - Includes players and the captain; spectators are left out
    - Sorted by name, falling back to email
    - Single projection query, so there's no N+1
  - The team is the one where the logged-in user is captain (`TeamService.getCaptainTeam`). If there isn't one, the endpoints return `404`.
  - `users.balance` and `teams.fund_balance` are widened to `numeric(12,2)` to match `top_up_requests.amount`. Run by hand, because `ddl-auto` won't change existing columns:
    ```sql
    ALTER TABLE users ALTER COLUMN balance TYPE numeric(12,2);
    ALTER TABLE teams ALTER COLUMN fund_balance TYPE numeric(12,2);
    ```
  - **Status:** compiles. Needs a full app restart and manual testing (checklist is in the PR description)
  - **Open question:** captains can currently approve their own top-up requests
