# Gong Soccer Backend: Progress Notes

## Done (merged into `main`)
- **PR #1**: Team-scoped membership model; login response now includes memberships.
- **PR #2**: Merged `master` into `main`.
- **PR #3**: Complete-profile endpoint (`POST /api/user/profile`, multipart with avatar upload) and personal balance (`GET /api/user/balance`). Merged 2026-08-31.

## In review
- **PR #4**: Top-up requests, branch `feature/top-up-requests` (opened 2026-09-30)
  - `POST /api/user/top-ups` with body `{ "amount": 12.5 }` returns `201`: `{ id, amount, status: "PENDING", createdAt }`
  - `GET /api/user/top-ups` returns the current user's requests, newest first, or `[]` if there are none
  - The user always comes from the JWT, never from the URL or body
  - Returns `400` when the amount is missing, <= 0, has more than 2 decimals, or isn't a number. Also `400` for more than 10 integer digits (storage limit only; there is no business maximum)
  - Code: `modules/topup/` (entity, repository, service, controller, DTOs); table `top_up_requests`
  - **Behavior change:** unauthenticated requests now return `401` instead of `403` on every endpoint (`SecurityConfig`). Wrong-role requests still return `403`.
  - **Status:** needs manual testing (checklist is in the PR description)

## Next / TODO
- [ ] Test PR #4 manually and merge it
- [ ] Captain approval flow for top-ups: notify the captain, approve or reject, and on `APPROVED` add the amount to `UserEntity.balance` (TODOs are in `TopUpController`, `TopUpService`, `UserService`)
- [ ] Multi-team support: move balance and top-ups to `/api/teams/{teamId}/...`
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
