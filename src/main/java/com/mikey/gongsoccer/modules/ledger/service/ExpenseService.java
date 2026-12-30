package com.mikey.gongsoccer.modules.ledger.service;

import com.mikey.gongsoccer.common.exception.ConflictException;
import com.mikey.gongsoccer.modules.ledger.dto.ExpenseDeletedResponse;
import com.mikey.gongsoccer.modules.ledger.dto.ExpenseRequest;
import com.mikey.gongsoccer.modules.ledger.dto.ExpenseResponse;
import com.mikey.gongsoccer.modules.ledger.entity.TransactionEntity;
import com.mikey.gongsoccer.modules.ledger.entity.TransactionType;
import com.mikey.gongsoccer.modules.ledger.repository.TransactionRepository;
import com.mikey.gongsoccer.modules.team.repository.TeamRepository;
import com.mikey.gongsoccer.modules.team.service.TeamService;
import com.mikey.gongsoccer.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Set;

// Records money a captain already spent from the team fund. The app moves no real money.
@Service
@RequiredArgsConstructor
public class ExpenseService {
    private static final List<TransactionType> EXPENSE_TYPES = List.of(TransactionType.PITCH_FEE, TransactionType.EQUIPMENT);

    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final TeamRepository teamRepository;
    private final TeamService teamService;

    @Transactional
    public ExpenseResponse record(Long captainId, ExpenseRequest request) {
        Long teamId = teamService.getCaptainTeamId(captainId);
        if (request.type() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type is required");
        }
        HandEntry entry = HandEntry.of(request.amount(), request.spentOn(), request.note());

        lockCaptain(captainId);
        if (teamRepository.subtractFromFundIfCovered(teamId, entry.amount()) == 0) {
            throw new ConflictException(PaybackService.FUND_TOO_LOW);
        }

        TransactionEntity expense = new TransactionEntity();
        expense.setTeamEntity(teamRepository.getReferenceById(teamId));
        expense.setRecordedBy(userRepository.getReferenceById(captainId));
        expense.setType(request.type().getTransactionType());
        expense.setAmount(entry.amount());
        expense.setOccurredAt(Instant.now());
        expense.setPaidOn(entry.date());
        expense.setNote(entry.note());
        transactionRepository.save(expense);

        return new ExpenseResponse(expense.getId(), request.type(), entry.amount(), entry.date(), entry.note(),
                teamRepository.findFundBalance(teamId));
    }

    @Transactional
    public ExpenseDeletedResponse delete(Long captainId, Long expenseId) {
        Long teamId = teamService.getCaptainTeamId(captainId);
        TransactionEntity expense = transactionRepository
                .findByIdAndTeamEntity_IdAndTypeInAndDeletedAtIsNull(expenseId, teamId, EXPENSE_TYPES)
                .orElseThrow(ExpenseService::expenseNotFound);

        lockCaptain(captainId);
        if (transactionRepository.markDeleted(expenseId, userRepository.getReferenceById(captainId), Instant.now()) == 0) {
            throw expenseNotFound();
        }
        teamRepository.addToFundBalance(teamId, expense.getAmount());
        return new ExpenseDeletedResponse(teamRepository.findFundBalance(teamId));
    }

    // The ledger row points at the captain, whose row a payback or a confirm locks before the team's.
    // Taking them in the same order here means the two can't deadlock.
    private void lockCaptain(Long captainId) {
        userRepository.lockBalances(Set.of(captainId));
    }

    private static ResponseStatusException expenseNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Expense not found");
    }
}
