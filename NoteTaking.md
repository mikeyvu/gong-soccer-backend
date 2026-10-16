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
