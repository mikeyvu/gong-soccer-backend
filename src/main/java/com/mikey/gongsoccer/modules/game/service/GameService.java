package com.mikey.gongsoccer.modules.game.service;

import com.mikey.gongsoccer.common.dto.PageResponse;
import com.mikey.gongsoccer.common.exception.ConflictException;
import com.mikey.gongsoccer.modules.game.dto.request.GameRequest;
import com.mikey.gongsoccer.modules.game.dto.response.GameDetailResponse;
import com.mikey.gongsoccer.modules.game.dto.response.GameHistoryItem;
import com.mikey.gongsoccer.modules.game.dto.response.GameHistoryResponse;
import com.mikey.gongsoccer.modules.game.dto.response.GameResponse;
import com.mikey.gongsoccer.modules.game.dto.response.RegisterResponse;
import com.mikey.gongsoccer.modules.game.dto.response.WithdrawResponse;
import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.game.entity.GameRegistrationEntity;
import com.mikey.gongsoccer.modules.game.entity.GameStatus;
import com.mikey.gongsoccer.modules.game.entity.RegistrationStatus;
import com.mikey.gongsoccer.modules.game.repository.GameRegistrationRepository;
import com.mikey.gongsoccer.modules.game.repository.GameRepository;
import com.mikey.gongsoccer.modules.game.repository.RegistrationRow;
import com.mikey.gongsoccer.modules.ledger.entity.TransactionType;
import com.mikey.gongsoccer.modules.ledger.service.LedgerService;
import com.mikey.gongsoccer.modules.team.entity.TeamMembershipEntity;
import com.mikey.gongsoccer.modules.team.repository.TeamMembershipRepository;
import com.mikey.gongsoccer.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// Games for the caller's team (one team per user, taken from the token).
//
// Money rules (the team fund is cash the club holds, so none of this changes it):
// - Registering for a free spot takes the fee off the player's balance; the balance must cover it.
// - Wait-listed players aren't charged. When a spot opens they're promoted and charged, even below zero.
// - Withdrawing, being moved to the wait list and a cancelled game refund the fee.
// Every charge and refund is recorded in the transactions table.
@Service
@RequiredArgsConstructor
public class GameService {
    private static final String CAPTAIN_ROLE = "ROLE_CAPTAIN";
    private static final int MIN_PLAYERS = 2;
    private static final int MAX_PLAYERS = 40;
    private static final int MAX_LOCATION_LENGTH = 80;
    private static final int MAX_FEE_INTEGER_DIGITS = 10;
    private static final int MAX_PAGE_SIZE = 50;

    private final GameRepository gameRepository;
    private final GameRegistrationRepository registrationRepository;
    private final TeamMembershipRepository teamMembershipRepository;
    private final UserRepository userRepository;
    private final LedgerService ledgerService;

    public enum ListFilter { UPCOMING, CANCELLED }

    // ---- Reads (any team member) ----

    @Transactional(readOnly = true)
    public List<GameResponse> list(Long userId, ListFilter filter) {
        TeamMembershipEntity membership = requireMembership(userId);
        Instant now = Instant.now();
        GameStatus status = filter == ListFilter.CANCELLED ? GameStatus.CANCELLED : GameStatus.SCHEDULED;
        List<GameEntity> games = gameRepository.findByTeamEntity_IdAndStatusAndStartsAtAfterOrderByStartsAtAscIdAsc(
                membership.getTeamEntity().getId(), status, now);
        if (games.isEmpty()) {
            return List.of();
        }

        List<Long> gameIds = games.stream().map(GameEntity::getId).toList();
        Map<Long, Map<RegistrationStatus, Long>> counts = new HashMap<>();
        for (Object[] row : registrationRepository.countByGameAndStatus(gameIds)) {
            counts.computeIfAbsent((Long) row[0], id -> new EnumMap<>(RegistrationStatus.class))
                    .put((RegistrationStatus) row[1], (Long) row[2]);
        }
        Map<Long, GameRegistrationEntity> mine = registrationRepository.findByGame_IdInAndUser_Id(gameIds, userId)
                .stream().collect(Collectors.toMap(r -> r.getGame().getId(), Function.identity()));

        return games.stream().map(game -> {
            Map<RegistrationStatus, Long> gameCounts = counts.getOrDefault(game.getId(), Map.of());
            GameRegistrationEntity my = mine.get(game.getId());
            Integer myPosition = my != null && my.getStatus() == RegistrationStatus.WAITLISTED
                    ? waitlistPosition(game.getId(), my) : null;
            return new GameResponse(
                    game.getId(),
                    GameTime.inTeamZone(game.getStartsAt()),
                    game.getLocation(),
                    game.getMaxPlayers(),
                    game.getFee(),
                    displayStatus(game, now),
                    gameCounts.getOrDefault(RegistrationStatus.REGISTERED, 0L),
                    gameCounts.getOrDefault(RegistrationStatus.WAITLISTED, 0L),
                    my != null ? my.getStatus().name() : "NONE",
                    myPosition);
        }).toList();
    }

    @Transactional(readOnly = true)
    public GameDetailResponse detail(Long userId, Long gameId) {
        TeamMembershipEntity membership = requireMembership(userId);
        GameEntity game = loadGame(gameId, membership, false);
        return toDetail(game, userId, isCaptain(membership), Instant.now());
    }

    // The caller's own games that are over (played or cancelled), newest first,
    // with totals over the whole history for the "Games played" and "Spent on games" tiles
    @Transactional(readOnly = true)
    public GameHistoryResponse history(Long userId, int page, int size) {
        if (page < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be 0 or greater");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Size must be between 1 and " + MAX_PAGE_SIZE);
        }
        Instant now = Instant.now();
        PageResponse<GameHistoryItem> items = PageResponse.from(registrationRepository
                .findHistory(userId, now, PageRequest.of(page, size))
                .map(registration -> {
                    GameEntity game = registration.getGame();
                    String outcome = registration.getStatus() == RegistrationStatus.WITHDRAWN ? "WITHDREW"
                            : game.getStatus() == GameStatus.CANCELLED ? "CANCELLED"
                            : "PLAYED";
                    return new GameHistoryItem(game.getId(), GameTime.inTeamZone(game.getStartsAt()),
                            game.getLocation(), game.getFee(), outcome, registration.getFeeCharged());
                }));
        Object[] totals = unwrap(registrationRepository.findPlayedTotals(userId, now));
        return GameHistoryResponse.of(items, ((Number) totals[0]).longValue(),
                ((BigDecimal) totals[1]).setScale(2));
    }

    // Spring Data may wrap a single multi-column row in an outer array
    private static Object[] unwrap(Object[] row) {
        return row.length == 1 && row[0] instanceof Object[] inner ? inner : row;
    }

    // ---- Captain writes ----

    @Transactional
    public GameDetailResponse create(Long userId, GameRequest request) {
        TeamMembershipEntity membership = requireCaptain(userId);
        Instant now = Instant.now();
        ValidGame valid = validate(request, now);

        GameEntity game = new GameEntity();
        game.setTeamEntity(membership.getTeamEntity());
        game.setStatus(GameStatus.SCHEDULED);
        game.setCreatedBy(userRepository.getReferenceById(userId));
        apply(game, valid);
        gameRepository.save(game);
        return toDetail(game, userId, true, now);
    }

    @Transactional
    public GameDetailResponse update(Long userId, Long gameId, GameRequest request) {
        TeamMembershipEntity membership = requireCaptain(userId);
        GameEntity game = loadGame(gameId, membership, true);
        Instant now = Instant.now();
        requireOpen(game, now);
        ValidGame valid = validate(request, now);

        long registered = registrationRepository.countByGame_IdAndStatus(game.getId(), RegistrationStatus.REGISTERED);
        // The edit form sends the unchanged fee, so only an actual change is refused
        if (registered > 0 && game.getFee().compareTo(valid.fee()) != 0) {
            throw new ConflictException(GameReasons.FEE_LOCKED);
        }
        apply(game, valid);

        if (registered > game.getMaxPlayers()) {
            moveLastRegisteredToWaitlist(game, (int) (registered - game.getMaxPlayers()), now);
        } else {
            promoteWhileSpace(game, registered, now);
        }
        return toDetail(game, userId, true, now);
    }

    // Refunds every registered player and clears the wait list
    @Transactional
    public GameDetailResponse cancel(Long userId, Long gameId) {
        TeamMembershipEntity membership = requireCaptain(userId);
        GameEntity game = loadGame(gameId, membership, true);
        Instant now = Instant.now();
        requireOpen(game, now);

        for (GameRegistrationEntity registration : registrationRepository
                .findByGame_IdAndStatusOrderByRegisteredAtDescIdDesc(game.getId(), RegistrationStatus.REGISTERED)) {
            refund(game, registration, now);
        }
        registrationRepository.deleteAll(registrationRepository
                .findByGame_IdAndStatusOrderByQueueKeyAscIdAsc(game.getId(), RegistrationStatus.WAITLISTED));

        game.setStatus(GameStatus.CANCELLED);
        game.setCancelledAt(now);
        registrationRepository.flush();
        return toDetail(game, userId, true, now);
    }

    // ---- Player actions (any member, captains included) ----

    @Transactional
    public RegisterResponse register(Long userId, Long gameId) {
        TeamMembershipEntity membership = requireMembership(userId);
        GameEntity game = loadGame(gameId, membership, true);
        Instant now = Instant.now();
        requireOpen(game, now);

        GameRegistrationEntity registration = registrationRepository.findByGame_IdAndUser_Id(game.getId(), userId)
                .orElse(null);
        if (registration != null && registration.getStatus() != RegistrationStatus.WITHDRAWN) {
            throw new ConflictException(GameReasons.ALREADY_REGISTERED);
        }
        if (registration == null) {
            registration = new GameRegistrationEntity();
            registration.setGame(game);
            registration.setUser(userRepository.getReferenceById(userId));
        }

        long registered = registrationRepository.countByGame_IdAndStatus(game.getId(), RegistrationStatus.REGISTERED);
        Integer position = null;
        if (registered < game.getMaxPlayers()) {
            BigDecimal fee = game.getFee();
            if (fee.signum() > 0 && userRepository.subtractIfCovered(userId, fee) == 0) {
                throw new ConflictException(GameReasons.INSUFFICIENT_BALANCE);
            }
            ledgerService.recordGameMovement(game, userId, TransactionType.GAME_FEE, fee, now);
            markRegistered(registration, fee, now);
            registrationRepository.save(registration);
        } else {
            Long maxKey = registrationRepository.findMaxQueueKey(game.getId());
            registration.setStatus(RegistrationStatus.WAITLISTED);
            registration.setJoinedAt(now);
            registration.setQueueKey(maxKey == null ? 1L : maxKey + 1);
            registration.setFeeCharged(BigDecimal.ZERO);
            registrationRepository.save(registration);
            position = waitlistPosition(game.getId(), registration);
        }
        return new RegisterResponse(registration.getStatus().name(), position, userRepository.findBalance(userId));
    }

    // Registered: refunded, and the first on the wait list moves up. Wait-listed: leaves the wait list.
    @Transactional
    public WithdrawResponse withdraw(Long userId, Long gameId) {
        TeamMembershipEntity membership = requireMembership(userId);
        GameEntity game = loadGame(gameId, membership, true);
        Instant now = Instant.now();
        requireOpen(game, now);

        GameRegistrationEntity registration = registrationRepository.findByGame_IdAndUser_Id(game.getId(), userId)
                .filter(r -> r.getStatus() != RegistrationStatus.WITHDRAWN)
                .orElseThrow(() -> new ConflictException(GameReasons.NOT_REGISTERED));

        if (registration.getStatus() == RegistrationStatus.REGISTERED) {
            refund(game, registration, now);
            registration.setStatus(RegistrationStatus.WITHDRAWN);
            registrationRepository.saveAndFlush(registration);
            long registered = registrationRepository.countByGame_IdAndStatus(game.getId(), RegistrationStatus.REGISTERED);
            promoteWhileSpace(game, registered, now);
        } else if (registration.getRegisteredAt() != null) {
            // Had a spot before being moved to the wait list: keep the row so history shows WITHDREW
            registration.setStatus(RegistrationStatus.WITHDRAWN);
            registration.setQueueKey(null);
            registration.setJoinedAt(null);
        } else {
            registrationRepository.delete(registration);
        }
        return new WithdrawResponse(RegistrationStatus.WITHDRAWN.name(), userRepository.findBalance(userId));
    }

    // ---- Moving players between the list and the wait list ----

    // Fills free spots from the front of the wait list, charging each promoted player (even below zero)
    private void promoteWhileSpace(GameEntity game, long registered, Instant now) {
        if (registered >= game.getMaxPlayers()) {
            return;
        }
        List<GameRegistrationEntity> waitlist = registrationRepository
                .findByGame_IdAndStatusOrderByQueueKeyAscIdAsc(game.getId(), RegistrationStatus.WAITLISTED);
        for (GameRegistrationEntity next : waitlist) {
            if (registered >= game.getMaxPlayers()) {
                break;
            }
            Long nextUserId = next.getUser().getId();
            BigDecimal fee = game.getFee();
            if (fee.signum() > 0) {
                userRepository.addToBalance(nextUserId, fee.negate());
                ledgerService.recordGameMovement(game, nextUserId, TransactionType.GAME_FEE, fee, now);
            }
            markRegistered(next, fee, now);
            registered++;
        }
    }

    // A smaller maxPlayers: the last to register are refunded and go to the top of the wait list,
    // keeping their registration order
    private void moveLastRegisteredToWaitlist(GameEntity game, int howMany, Instant now) {
        List<GameRegistrationEntity> lastFirst = registrationRepository
                .findByGame_IdAndStatusOrderByRegisteredAtDescIdDesc(game.getId(), RegistrationStatus.REGISTERED)
                .subList(0, howMany);
        Long minKey = registrationRepository.findMinQueueKey(game.getId());
        long key = (minKey == null ? 1L : minKey) - 1;
        // lastFirst is newest first, so walking it gives the newest the highest key below the old front
        for (GameRegistrationEntity registration : lastFirst) {
            refund(game, registration, now);
            registration.setStatus(RegistrationStatus.WAITLISTED);
            registration.setJoinedAt(now);
            registration.setQueueKey(key--);
        }
    }

    private static void markRegistered(GameRegistrationEntity registration, BigDecimal fee, Instant now) {
        registration.setStatus(RegistrationStatus.REGISTERED);
        registration.setRegisteredAt(now);
        registration.setJoinedAt(null);
        registration.setQueueKey(null);
        registration.setFeeCharged(fee);
    }

    private void refund(GameEntity game, GameRegistrationEntity registration, Instant now) {
        BigDecimal charged = registration.getFeeCharged();
        if (charged != null && charged.signum() > 0) {
            Long playerId = registration.getUser().getId();
            userRepository.addToBalance(playerId, charged);
            ledgerService.recordGameMovement(game, playerId, TransactionType.GAME_REFUND, charged, now);
        }
        registration.setFeeCharged(BigDecimal.ZERO);
    }

    private int waitlistPosition(Long gameId, GameRegistrationEntity registration) {
        return (int) registrationRepository.countByGame_IdAndStatusAndQueueKeyLessThan(
                gameId, RegistrationStatus.WAITLISTED, registration.getQueueKey()) + 1;
    }

    // ---- Building the detail ----

    private GameDetailResponse toDetail(GameEntity game, Long viewerId, boolean captain, Instant now) {
        List<RegistrationRow> rows = registrationRepository.findRows(game.getId());

        List<RegistrationRow> registered = rows.stream()
                .filter(row -> row.status() == RegistrationStatus.REGISTERED)
                .sorted(Comparator.comparing(RegistrationRow::registeredAt).thenComparing(RegistrationRow::userId))
                .toList();
        List<RegistrationRow> waiting = rows.stream()
                .filter(row -> row.status() == RegistrationStatus.WAITLISTED)
                .sorted(Comparator.comparing(RegistrationRow::queueKey).thenComparing(RegistrationRow::userId))
                .toList();

        List<GameDetailResponse.Player> players = registered.stream()
                .map(row -> new GameDetailResponse.Player(row.userId(), row.fullName(),
                        captain ? row.email() : null, row.avatarUrl(), GameTime.inTeamZone(row.registeredAt())))
                .toList();
        List<GameDetailResponse.WaitlistEntry> waitlist = new ArrayList<>();
        Integer myPosition = null;
        for (int i = 0; i < waiting.size(); i++) {
            RegistrationRow row = waiting.get(i);
            waitlist.add(new GameDetailResponse.WaitlistEntry(row.userId(), row.fullName(),
                    captain ? row.email() : null, row.avatarUrl(), i + 1, GameTime.inTeamZone(row.joinedAt())));
            if (row.userId().equals(viewerId)) {
                myPosition = i + 1;
            }
        }
        String myStatus = rows.stream()
                .filter(row -> row.userId().equals(viewerId))
                .map(row -> row.status().name())
                .findFirst().orElse("NONE");
        BigDecimal feesCollected = captain
                ? registered.stream().map(RegistrationRow::feeCharged).reduce(BigDecimal.ZERO, BigDecimal::add)
                : null;

        return new GameDetailResponse(
                game.getId(),
                GameTime.inTeamZone(game.getStartsAt()),
                game.getLocation(),
                game.getMaxPlayers(),
                game.getFee(),
                displayStatus(game, now),
                registered.size(),
                waiting.size(),
                myStatus,
                myPosition,
                players,
                waitlist,
                feesCollected);
    }

    // ---- Access, state and validation ----

    // One team per user: the caller's only membership. No team → 403.
    private TeamMembershipEntity requireMembership(Long userId) {
        return teamMembershipRepository.findFirstByUserEntity_Id(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Join a team first"));
    }

    private TeamMembershipEntity requireCaptain(Long userId) {
        TeamMembershipEntity membership = requireMembership(userId);
        if (!isCaptain(membership)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Captains only");
        }
        return membership;
    }

    private static boolean isCaptain(TeamMembershipEntity membership) {
        return CAPTAIN_ROLE.equals(membership.getRoleEntity().getName());
    }

    // 404 for a game in another team, so its existence isn't revealed
    private GameEntity loadGame(Long gameId, TeamMembershipEntity membership, boolean forUpdate) {
        return (forUpdate ? gameRepository.findByIdForUpdate(gameId) : gameRepository.findById(gameId))
                .filter(game -> game.getTeamEntity().getId().equals(membership.getTeamEntity().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Game not found"));
    }

    private static void requireOpen(GameEntity game, Instant now) {
        if (game.getStatus() != GameStatus.SCHEDULED || !game.getStartsAt().isAfter(now)) {
            throw new ConflictException(GameReasons.GAME_CLOSED);
        }
    }

    // PLAYED isn't stored: a scheduled game whose start time has passed
    private static String displayStatus(GameEntity game, Instant now) {
        if (game.getStatus() == GameStatus.CANCELLED) {
            return "CANCELLED";
        }
        return game.getStartsAt().isAfter(now) ? "SCHEDULED" : "PLAYED";
    }

    private record ValidGame(Instant startsAt, String location, int maxPlayers, BigDecimal fee) {
    }

    private static ValidGame validate(GameRequest request, Instant now) {
        if (request == null || request.startsAt() == null) {
            throw badRequest("Start time is required");
        }
        Instant startsAt = request.startsAt().toInstant();
        if (!startsAt.isAfter(now)) {
            throw badRequest("Start time must be in the future");
        }
        String location = request.location() == null ? "" : request.location().trim();
        if (location.isEmpty() || location.length() > MAX_LOCATION_LENGTH) {
            throw badRequest("Location is required, at most " + MAX_LOCATION_LENGTH + " characters");
        }
        Integer maxPlayers = request.maxPlayers();
        if (maxPlayers == null || maxPlayers < MIN_PLAYERS || maxPlayers > MAX_PLAYERS) {
            throw badRequest("Max players must be between " + MIN_PLAYERS + " and " + MAX_PLAYERS);
        }
        BigDecimal fee = request.fee();
        if (fee == null || fee.signum() < 0) {
            throw badRequest("Fee must be 0 or more");
        }
        BigDecimal normalized = fee.stripTrailingZeros();
        if (normalized.scale() > 2 || normalized.precision() - normalized.scale() > MAX_FEE_INTEGER_DIGITS) {
            throw badRequest("Fee can have at most 2 decimal places");
        }
        return new ValidGame(startsAt, location, maxPlayers, fee.setScale(2));
    }

    private static void apply(GameEntity game, ValidGame valid) {
        game.setStartsAt(valid.startsAt());
        game.setLocation(valid.location());
        game.setMaxPlayers(valid.maxPlayers());
        game.setFee(valid.fee());
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
