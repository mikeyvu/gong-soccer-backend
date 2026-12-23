package com.mikey.gongsoccer.modules.game.service;

import com.mikey.gongsoccer.common.dto.PageResponse;
import com.mikey.gongsoccer.common.exception.ConflictException;
import com.mikey.gongsoccer.modules.game.dto.request.ConfirmGameRequest;
import com.mikey.gongsoccer.modules.game.dto.request.GameRequest;
import com.mikey.gongsoccer.modules.game.dto.response.GameDetailResponse;
import com.mikey.gongsoccer.modules.game.dto.response.GameHistoryItem;
import com.mikey.gongsoccer.modules.game.dto.response.GameHistoryResponse;
import com.mikey.gongsoccer.modules.game.dto.response.GameResponse;
import com.mikey.gongsoccer.modules.game.dto.response.PastGameResponse;
import com.mikey.gongsoccer.modules.game.dto.response.RegisterResponse;
import com.mikey.gongsoccer.modules.game.dto.response.WithdrawResponse;
import com.mikey.gongsoccer.modules.game.entity.Attendance;
import com.mikey.gongsoccer.modules.game.entity.FeeStatus;
import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.game.entity.GameOutcome;
import com.mikey.gongsoccer.modules.game.entity.GameRegistrationEntity;
import com.mikey.gongsoccer.modules.game.entity.GameStatus;
import com.mikey.gongsoccer.modules.game.entity.RegistrationStatus;
import com.mikey.gongsoccer.modules.game.repository.GameRegistrationRepository;
import com.mikey.gongsoccer.modules.game.repository.GameRepository;
import com.mikey.gongsoccer.modules.game.repository.PastGameRow;
import com.mikey.gongsoccer.modules.game.repository.RegistrationRow;
import com.mikey.gongsoccer.modules.ledger.entity.TransactionType;
import com.mikey.gongsoccer.modules.ledger.service.LedgerService;
import com.mikey.gongsoccer.modules.team.entity.TeamMembershipEntity;
import com.mikey.gongsoccer.modules.team.repository.TeamMembershipRepository;
import com.mikey.gongsoccer.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

// Games for the caller's team (one team per user, taken from the token).
//
// Money rules (the team fund is cash the club holds, so none of this changes it):
// - Registering or joining the wait list takes the fee off the player's balance; the balance must cover it.
//   The fee is pending until the captain confirms who played. Moving between the two lists moves no money.
// - Withdrawing, leaving the wait list and a cancelled game refund the whole fee.
// - Confirming settles every fee once: full for those who played (including players who just turned up),
//   half for a no-show, and a full refund for those still waiting.
// - A game never takes a balance below zero.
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
    private static final LocalDate MIN_DATE = LocalDate.of(1, 1, 1);
    private static final LocalDate MAX_DATE = LocalDate.of(9999, 12, 31);

    private final GameRepository gameRepository;
    private final GameRegistrationRepository registrationRepository;
    private final TeamMembershipRepository teamMembershipRepository;
    private final UserRepository userRepository;
    private final LedgerService ledgerService;

    public enum ListFilter { UPCOMING, CANCELLED, PLAYED }

    public enum HistorySort { NEWEST, OLDEST }

    // ---- Reads (any team member) ----

    @Transactional(readOnly = true)
    public List<GameResponse> list(Long userId, ListFilter filter) {
        TeamMembershipEntity membership = requireMembership(userId);
        Instant now = Instant.now();
        Long teamId = membership.getTeamEntity().getId();
        List<GameEntity> games = switch (filter) {
            case UPCOMING -> gameRepository.findByTeamEntity_IdAndStatusAndStartsAtAfterOrderByStartsAtAscIdAsc(
                    teamId, GameStatus.SCHEDULED, now);
            case CANCELLED -> gameRepository.findByTeamEntity_IdAndStatusAndStartsAtAfterOrderByStartsAtAscIdAsc(
                    teamId, GameStatus.CANCELLED, now);
            case PLAYED -> gameRepository
                    .findTop50ByTeamEntity_IdAndStatusAndStartsAtLessThanEqualOrderByStartsAtDescIdDesc(
                            teamId, GameStatus.SCHEDULED, now);
        };
        return toResponses(games, userId, now);
    }

    private List<GameResponse> toResponses(List<GameEntity> games, Long userId, Instant now) {
        if (games.isEmpty()) {
            return List.of();
        }

        List<Long> gameIds = games.stream().map(GameEntity::getId).toList();
        Map<Long, Map<RegistrationStatus, Long>> counts = statusCounts(games);
        Map<Long, Long> playedCounts = playedCounts(games);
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
                    myPosition,
                    FeeStatus.of(my != null ? my.getFeeCharged() : null, game).name(),
                    GameTime.inTeamZone(game.getConfirmedAt()),
                    playedCounts.get(game.getId()));
        }).toList();
    }

    // How many players each game has per status, in one query
    private Map<Long, Map<RegistrationStatus, Long>> statusCounts(List<GameEntity> games) {
        Map<Long, Map<RegistrationStatus, Long>> counts = new HashMap<>();
        for (Object[] row : registrationRepository.countByGameAndStatus(
                games.stream().map(GameEntity::getId).toList())) {
            counts.computeIfAbsent((Long) row[0], id -> new EnumMap<>(RegistrationStatus.class))
                    .put((RegistrationStatus) row[1], (Long) row[2]);
        }
        return counts;
    }

    // How many played each confirmed game, in one query. Games not confirmed yet are left out.
    private Map<Long, Long> playedCounts(List<GameEntity> games) {
        Map<Long, Long> counts = new HashMap<>();
        for (GameEntity game : games) {
            if (game.getConfirmedAt() != null) {
                counts.put(game.getId(), 0L);
            }
        }
        if (!counts.isEmpty()) {
            for (Object[] row : registrationRepository.countPlayedByGame(List.copyOf(counts.keySet()))) {
                counts.put((Long) row[0], (Long) row[1]);
            }
        }
        return counts;
    }

    private static PageRequest pageRequest(int page, int size) {
        if (page < 0) {
            throw badRequest("Page must be 0 or greater");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw badRequest("Size must be between 1 and " + MAX_PAGE_SIZE);
        }
        return PageRequest.of(page, size);
    }

    @Transactional(readOnly = true)
    public GameDetailResponse detail(Long userId, Long gameId) {
        TeamMembershipEntity membership = requireMembership(userId);
        GameEntity game = loadGame(gameId, membership, false);
        return toDetail(game, userId, isCaptain(membership), Instant.now());
    }

    // The caller's own games that are over (played or cancelled), newest first,
    // with totals over the whole history for the "Games played" and "Spent on games" tiles.
    @Transactional(readOnly = true)
    public GameHistoryResponse history(Long userId, int page, int size) {
        Pageable pageable = pageRequest(page, size);
        Instant now = Instant.now();
        Page<GameRegistrationEntity> registrations = registrationRepository.findHistory(userId, now, pageable);
        Map<Long, Long> playedCounts = playedCounts(
                registrations.getContent().stream().map(GameRegistrationEntity::getGame).toList());
        PageResponse<GameHistoryItem> items = PageResponse.from(registrations.map(registration -> {
            GameEntity game = registration.getGame();
            String outcome = registration.getStatus() == RegistrationStatus.WITHDRAWN ? "WITHDREW"
                    : game.getStatus() == GameStatus.CANCELLED ? "CANCELLED"
                    : registration.getAttendance() == Attendance.NO_SHOW ? "NO_SHOW"
                    : "PLAYED";
            return new GameHistoryItem(game.getId(), GameTime.inTeamZone(game.getStartsAt()),
                    game.getLocation(), game.getFee(), outcome, registration.getFeeCharged(),
                    FeeStatus.of(registration.getFeeCharged(), game).name(),
                    playedCounts.get(game.getId()));
        }));
        Object[] totals = unwrap(registrationRepository.findPlayedTotals(userId, now));
        return GameHistoryResponse.of(items, ((Number) totals[0]).longValue(),
                ((BigDecimal) totals[1]).setScale(2));
    }

    // The Game history screen: the team's games that have started and weren't cancelled. Everyone gets the games they
    // had a spot in; captains also get the ones they didn't (NOT_JOINED). Every filter is optional (null).
    @Transactional(readOnly = true)
    public PageResponse<PastGameResponse> pastGames(Long userId, GameOutcome outcome, HistorySort sort,
                                                    LocalDate from, LocalDate to, int page, int size) {
        TeamMembershipEntity membership = requireMembership(userId);
        boolean captain = isCaptain(membership);
        if (outcome == GameOutcome.NOT_JOINED && !captain) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Captains only");
        }
        Set<GameOutcome> outcomes = outcome != null ? EnumSet.of(outcome)
                : captain ? EnumSet.allOf(GameOutcome.class)
                : EnumSet.of(GameOutcome.PLAYED, GameOutcome.NO_SHOW);

        LocalDate first = from == null ? MIN_DATE : from;
        LocalDate last = to == null ? MAX_DATE : to;
        if (first.isBefore(MIN_DATE) || first.isAfter(MAX_DATE) || last.isBefore(MIN_DATE) || last.isAfter(MAX_DATE)) {
            throw badRequest("Dates must be YYYY-MM-DD");
        }
        if (first.isAfter(last)) {
            throw badRequest("From can't be after to");
        }

        Sort.Direction direction = sort == HistorySort.OLDEST ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = pageRequest(page, size).withSort(direction, "startsAt", "id");
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            throw badRequest("Page is too large");
        }

        // The end is the start of the next day, not 24 hours later: days with a clock change are 23 or 25 hours long
        Page<PastGameRow> rows = gameRepository.findPastGames(membership.getTeamEntity().getId(), userId,
                Instant.now(), GameTime.startOfDay(first), GameTime.startOfDay(last.plusDays(1)),
                outcomes.stream().map(GameOutcome::name).toList(), pageable);
        return new PageResponse<>(toPastGames(rows.getContent()), rows.getNumber(), rows.getSize(),
                rows.getTotalElements(), rows.getTotalPages());
    }

    private List<PastGameResponse> toPastGames(List<PastGameRow> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<GameEntity> games = rows.stream().map(PastGameRow::game).toList();
        Map<Long, Map<RegistrationStatus, Long>> counts = statusCounts(games);
        Map<Long, Long> playedCounts = playedCounts(games);
        return rows.stream().map(row -> {
            GameEntity game = row.game();
            BigDecimal charged = row.registration() == null ? BigDecimal.ZERO : row.registration().getFeeCharged();
            return new PastGameResponse(game.getId(), GameTime.inTeamZone(game.getStartsAt()),
                    game.getLocation(), game.getFee(), GameOutcome.of(row.registration()).name(), charged,
                    FeeStatus.of(charged, game).name(), GameTime.inTeamZone(game.getConfirmedAt()),
                    counts.getOrDefault(game.getId(), Map.of()).getOrDefault(RegistrationStatus.REGISTERED, 0L),
                    playedCounts.get(game.getId()));
        }).toList();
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
        long waiting = registrationRepository.countByGame_IdAndStatus(game.getId(), RegistrationStatus.WAITLISTED);
        // The edit form sends the unchanged fee, so only an actual change is refused
        if (registered + waiting > 0 && game.getFee().compareTo(valid.fee()) != 0) {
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

    // Refunds every registered and wait-listed player and clears the wait list
    @Transactional
    public GameDetailResponse cancel(Long userId, Long gameId) {
        TeamMembershipEntity membership = requireCaptain(userId);
        GameEntity game = loadGame(gameId, membership, true);
        Instant now = Instant.now();
        requireOpen(game, now);

        // In user id order, the same order confirm locks balances in
        for (GameRegistrationEntity registration : activeByUserId(game).values()) {
            refund(game, registration, now);
            if (registration.getStatus() == RegistrationStatus.WAITLISTED) {
                registrationRepository.delete(registration);
            }
        }

        game.setStatus(GameStatus.CANCELLED);
        game.setCancelledAt(now);
        registrationRepository.flush();
        return toDetail(game, userId, true, now);
    }

    // The captain says who played, once, after the game has started. Settles every pending fee, all or nothing:
    // everything is checked before any money moves, and the game row lock keeps two confirms apart.
    @Transactional
    public GameDetailResponse confirm(Long userId, Long gameId, ConfirmGameRequest request) {
        TeamMembershipEntity membership = requireCaptain(userId);
        GameEntity game = loadGame(gameId, membership, true);
        Instant now = Instant.now();
        if (game.getStatus() != GameStatus.SCHEDULED || game.getStartsAt().isAfter(now)) {
            throw new ConflictException(GameReasons.GAME_NOT_PLAYED);
        }
        if (game.getConfirmedAt() != null) {
            throw new ConflictException(GameReasons.ALREADY_CONFIRMED);
        }
        Set<Long> played = validatePlayed(request, membership.getTeamEntity().getId());

        SortedMap<Long, GameRegistrationEntity> registrations = activeByUserId(game);
        addTurnedUp(game, played, registrations);
        requireFeesCovered(game, played, registrations);

        for (Map.Entry<Long, GameRegistrationEntity> entry : registrations.entrySet()) {
            GameRegistrationEntity registration = entry.getValue();
            if (played.contains(entry.getKey())) {
                if (!takeMissingFee(game, registration, now)) {
                    throw new ConflictException(GameReasons.INSUFFICIENT_BALANCE, List.of(entry.getKey()));
                }
                if (registration.getStatus() != RegistrationStatus.REGISTERED) {
                    markRegistered(registration, now);
                }
                registration.setAttendance(Attendance.PLAYED);
                registrationRepository.save(registration);
            } else if (registration.getStatus() == RegistrationStatus.REGISTERED) {
                refundHalf(game, registration, now);
                registration.setAttendance(Attendance.NO_SHOW);
            } else {
                refund(game, registration, now);
                registrationRepository.delete(registration);
            }
        }

        game.setConfirmedAt(now);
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

        // The wait list takes the fee too, so moving up later needs no charge
        if (!takeMissingFee(game, registration, now)) {
            throw new ConflictException(GameReasons.INSUFFICIENT_BALANCE);
        }
        long registered = registrationRepository.countByGame_IdAndStatus(game.getId(), RegistrationStatus.REGISTERED);
        Integer position = null;
        if (registered < game.getMaxPlayers()) {
            markRegistered(registration, now);
            registrationRepository.save(registration);
        } else {
            Long maxKey = registrationRepository.findMaxQueueKey(game.getId());
            registration.setStatus(RegistrationStatus.WAITLISTED);
            registration.setJoinedAt(now);
            registration.setQueueKey(maxKey == null ? 1L : maxKey + 1);
            registrationRepository.save(registration);
            position = waitlistPosition(game.getId(), registration);
        }
        return new RegisterResponse(registration.getStatus().name(), position, userRepository.findBalance(userId));
    }

    // Refunds the whole fee. Registered: the first on the wait list moves up. Wait-listed: leaves the wait list.
    @Transactional
    public WithdrawResponse withdraw(Long userId, Long gameId) {
        TeamMembershipEntity membership = requireMembership(userId);
        GameEntity game = loadGame(gameId, membership, true);
        Instant now = Instant.now();
        requireOpen(game, now);

        GameRegistrationEntity registration = registrationRepository.findByGame_IdAndUser_Id(game.getId(), userId)
                .filter(r -> r.getStatus() != RegistrationStatus.WITHDRAWN)
                .orElseThrow(() -> new ConflictException(GameReasons.NOT_REGISTERED));

        refund(game, registration, now);
        if (registration.getStatus() == RegistrationStatus.REGISTERED) {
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

    // Fills free spots from the front of the wait list. Their fee is already held, so no money moves, except for
    // players who joined before the wait list took fees: they pay now, or stay waiting if they can't cover it.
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
            if (!takeMissingFee(game, next, now)) {
                continue;
            }
            markRegistered(next, now);
            registered++;
        }
    }

    // A smaller maxPlayers: the last to register go to the top of the wait list, keeping their
    // registration order. Their fee stays pending.
    private void moveLastRegisteredToWaitlist(GameEntity game, int howMany, Instant now) {
        List<GameRegistrationEntity> lastFirst = registrationRepository
                .findByGame_IdAndStatusOrderByRegisteredAtDescIdDesc(game.getId(), RegistrationStatus.REGISTERED)
                .subList(0, howMany);
        Long minKey = registrationRepository.findMinQueueKey(game.getId());
        long key = (minKey == null ? 1L : minKey) - 1;
        // lastFirst is newest first, so walking it gives the newest the highest key below the old front
        for (GameRegistrationEntity registration : lastFirst) {
            registration.setStatus(RegistrationStatus.WAITLISTED);
            registration.setJoinedAt(now);
            registration.setQueueKey(key--);
        }
    }

    private static void markRegistered(GameRegistrationEntity registration, Instant now) {
        registration.setStatus(RegistrationStatus.REGISTERED);
        registration.setRegisteredAt(now);
        registration.setJoinedAt(null);
        registration.setQueueKey(null);
    }

    // ---- Money ----

    private static BigDecimal missingFee(GameEntity game, GameRegistrationEntity registration) {
        return game.getFee().subtract(registration.getFeeCharged()).max(BigDecimal.ZERO);
    }

    // Takes what the player hasn't paid yet. False, with nothing changed, if their balance can't cover it.
    private boolean takeMissingFee(GameEntity game, GameRegistrationEntity registration, Instant now) {
        BigDecimal missing = missingFee(game, registration);
        if (missing.signum() == 0) {
            return true;
        }
        Long playerId = registration.getUser().getId();
        if (userRepository.subtractIfCovered(playerId, missing) == 0) {
            return false;
        }
        ledgerService.recordGameMovement(game, playerId, TransactionType.GAME_FEE, missing, now);
        registration.setFeeCharged(registration.getFeeCharged().add(missing));
        return true;
    }

    // A no-show: an odd cent stays with the kept half ($12.55: $6.28 kept, $6.27 back)
    private void refundHalf(GameEntity game, GameRegistrationEntity registration, Instant now) {
        BigDecimal charged = registration.getFeeCharged();
        BigDecimal kept = charged.divide(BigDecimal.valueOf(2), 2, RoundingMode.UP);
        giveBack(game, registration, charged.subtract(kept), now);
    }

    private void refund(GameEntity game, GameRegistrationEntity registration, Instant now) {
        giveBack(game, registration, registration.getFeeCharged(), now);
    }

    private void giveBack(GameEntity game, GameRegistrationEntity registration, BigDecimal amount, Instant now) {
        if (amount.signum() > 0) {
            Long playerId = registration.getUser().getId();
            userRepository.addToBalance(playerId, amount);
            ledgerService.recordGameMovement(game, playerId, TransactionType.GAME_REFUND, amount, now);
            registration.setFeeCharged(registration.getFeeCharged().subtract(amount));
        }
    }

    // ---- Confirming ----

    // Registered and wait-listed players, by user id
    private SortedMap<Long, GameRegistrationEntity> activeByUserId(GameEntity game) {
        SortedMap<Long, GameRegistrationEntity> active = new TreeMap<>();
        for (GameRegistrationEntity registration : registrationRepository.findByGame_Id(game.getId())) {
            if (registration.getStatus() != RegistrationStatus.WITHDRAWN) {
                active.put(registration.getUser().getId(), registration);
            }
        }
        return active;
    }

    // Adds a row for everyone who played without being signed up, reusing the row of a player who had withdrawn
    private void addTurnedUp(GameEntity game, Set<Long> played, SortedMap<Long, GameRegistrationEntity> registrations) {
        for (Long playerId : played) {
            registrations.computeIfAbsent(playerId, id -> registrationRepository
                    .findByGame_IdAndUser_Id(game.getId(), id)
                    .orElseGet(() -> {
                        GameRegistrationEntity added = new GameRegistrationEntity();
                        added.setGame(game);
                        added.setUser(userRepository.getReferenceById(id));
                        return added;
                    }));
        }
    }

    // Locks every balance the confirm may change, then lists all the players who can't cover what they owe
    private void requireFeesCovered(
            GameEntity game, Set<Long> played, SortedMap<Long, GameRegistrationEntity> registrations) {
        if (registrations.isEmpty()) {
            return;
        }
        List<Long> cannotCover = new ArrayList<>();
        for (Object[] row : userRepository.lockBalances(registrations.keySet())) {
            Long playerId = ((Number) row[0]).longValue();
            BigDecimal missing = missingFee(game, registrations.get(playerId));
            if (played.contains(playerId) && missing.signum() > 0 && ((BigDecimal) row[1]).compareTo(missing) < 0) {
                cannotCover.add(playerId);
            }
        }
        if (!cannotCover.isEmpty()) {
            throw new ConflictException(GameReasons.INSUFFICIENT_BALANCE, cannotCover);
        }
    }

    // Repeated ids count once
    private Set<Long> validatePlayed(ConfirmGameRequest request, Long teamId) {
        if (request == null || request.playedUserIds() == null) {
            throw badRequest("playedUserIds is required");
        }
        Set<Long> played = new HashSet<>(request.playedUserIds());
        if (played.contains(null)) {
            throw badRequest("playedUserIds can't hold null");
        }
        if (!played.isEmpty()
                && !new HashSet<>(teamMembershipRepository.findMemberIds(teamId, played)).containsAll(played)) {
            throw badRequest("Everyone in playedUserIds must be in the team");
        }
        return played;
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
                        captain ? row.email() : null, row.avatarUrl(), GameTime.inTeamZone(row.registeredAt()),
                        row.attendance() != null ? row.attendance().name() : null))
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
        Long playedCount = game.getConfirmedAt() == null ? null
                : rows.stream().filter(row -> row.attendance() == Attendance.PLAYED).count();
        RegistrationRow mine = rows.stream()
                .filter(row -> row.userId().equals(viewerId))
                .findFirst().orElse(null);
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
                mine != null ? mine.status().name() : "NONE",
                myPosition,
                FeeStatus.of(mine != null ? mine.feeCharged() : null, game).name(),
                GameTime.inTeamZone(game.getConfirmedAt()),
                playedCount,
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
