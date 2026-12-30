package com.mikey.gongsoccer.modules.ledger.service;

import com.mikey.gongsoccer.common.DateRange;
import com.mikey.gongsoccer.common.dto.PageResponse;
import com.mikey.gongsoccer.modules.game.service.GameService.HistorySort;
import com.mikey.gongsoccer.modules.game.service.GameTime;
import com.mikey.gongsoccer.modules.ledger.dto.MoneyFilter;
import com.mikey.gongsoccer.modules.ledger.dto.MoneyKind;
import com.mikey.gongsoccer.modules.ledger.dto.RefundReason;
import com.mikey.gongsoccer.modules.ledger.dto.TransactionResponse;
import com.mikey.gongsoccer.modules.ledger.dto.TransactionResponse.Person;
import com.mikey.gongsoccer.modules.ledger.repository.MoneyEntryRepository;
import com.mikey.gongsoccer.modules.ledger.repository.MoneyEntryRow;
import com.mikey.gongsoccer.modules.team.service.TeamService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

// The captain's Transactions screen: the team's money, newest first unless asked otherwise
@Service
@RequiredArgsConstructor
public class TransactionService {
    private static final int MAX_PAGE_SIZE = 50;

    private final MoneyEntryRepository moneyEntryRepository;
    private final TeamService teamService;

    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> list(Long captainId, MoneyFilter filter, HistorySort sort,
                                                  LocalDate from, LocalDate to, int page, int size) {
        if (page < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be 0 or greater");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Size must be between 1 and " + MAX_PAGE_SIZE);
        }
        DateRange range = DateRange.of(from, to);
        Set<MoneyKind> kinds = filter == null ? EnumSet.allOf(MoneyKind.class) : filter.getKinds();
        Long teamId = teamService.getCaptainTeamId(captainId);

        long total = moneyEntryRepository.count(teamId, kinds, range.first(), range.last());
        List<MoneyEntryRow> rows = moneyEntryRepository.find(teamId, kinds, range.first(), range.last(),
                sort == HistorySort.OLDEST, size, (long) page * size);
        int totalPages = (int) ((total + size - 1) / size);
        return new PageResponse<>(toResponses(rows), page, size, total, totalPages);
    }

    private List<TransactionResponse> toResponses(List<MoneyEntryRow> rows) {
        Map<Long, List<Person>> payers = moneyEntryRepository.findPayers(
                gameIds(rows, row -> row.kind() == MoneyKind.GAME_FEES));
        Map<Long, List<Person>> refunded = moneyEntryRepository.findRefunded(
                gameIds(rows, row -> row.refundReason() == RefundReason.GAME_CANCELLED));
        return rows.stream().map(row -> {
            List<Person> people = row.kind() == MoneyKind.GAME_FEES ? payers.get(row.gameId())
                    : row.refundReason() == RefundReason.GAME_CANCELLED ? refunded.get(row.gameId())
                    : null;
            return new TransactionResponse(row.id(), row.kind(), row.amount(), row.date(),
                    GameTime.inTeamZone(row.occurredAt()), row.playerName(), row.location(), row.refundReason(),
                    row.note(), row.paybackId(), row.expenseId(), people == null ? List.of() : people);
        }).toList();
    }

    private static List<Long> gameIds(List<MoneyEntryRow> rows, Predicate<MoneyEntryRow> wanted) {
        return rows.stream().filter(wanted).map(MoneyEntryRow::gameId).toList();
    }
}
