package com.mikey.gongsoccer.modules.ledger.service;

import com.mikey.gongsoccer.common.MoneyAmounts;
import com.mikey.gongsoccer.common.exception.ConflictException;
import com.mikey.gongsoccer.modules.game.service.GameTime;
import com.mikey.gongsoccer.modules.ledger.dto.PaybackDeletedResponse;
import com.mikey.gongsoccer.modules.ledger.dto.PaybackRequest;
import com.mikey.gongsoccer.modules.ledger.dto.PaybackResponse;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;

// Records money a captain gave back to a player in real life. The app moves no real money.
@Service
@RequiredArgsConstructor
public class PaybackService {
    public static final String BALANCE_TOO_LOW = "BALANCE_TOO_LOW";
    public static final String FUND_TOO_LOW = "FUND_TOO_LOW";
    private static final int MAX_NOTE_LENGTH = 100;

    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final TeamRepository teamRepository;
    private final TeamService teamService;

    @Transactional
    public PaybackResponse record(Long captainId, Long playerId, PaybackRequest request) {
        Long teamId = teamService.getCaptainTeamId(captainId);
        if (!teamService.isMember(playerId, teamId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Player not found");
        }
        MoneyAmounts.validate(request.amount());
        BigDecimal amount = request.amount().setScale(2, RoundingMode.UNNECESSARY);
        LocalDate paidOn = paidOn(request.paidOn());
        String note = note(request.note());

        lockUsers(playerId, captainId);
        if (userRepository.subtractIfCovered(playerId, amount) == 0) {
            throw new ConflictException(BALANCE_TOO_LOW);
        }
        if (teamRepository.subtractFromFundIfCovered(teamId, amount) == 0) {
            throw new ConflictException(FUND_TOO_LOW);
        }

        TransactionEntity payback = new TransactionEntity();
        payback.setTeamEntity(teamRepository.getReferenceById(teamId));
        payback.setUserEntity(userRepository.getReferenceById(playerId));
        payback.setRecordedBy(userRepository.getReferenceById(captainId));
        payback.setType(TransactionType.PLAYER_PAYBACK);
        payback.setAmount(amount);
        payback.setOccurredAt(Instant.now());
        payback.setPaidOn(paidOn);
        payback.setNote(note);
        transactionRepository.save(payback);

        return new PaybackResponse(payback.getId(), playerId, amount, paidOn, note,
                userRepository.findBalance(playerId), teamRepository.findFundBalance(teamId));
    }

    // The player may have left the team since, so membership isn't checked
    @Transactional
    public PaybackDeletedResponse delete(Long captainId, Long paybackId) {
        Long teamId = teamService.getCaptainTeamId(captainId);
        TransactionEntity payback = transactionRepository
                .findByIdAndTeamEntity_IdAndTypeAndDeletedAtIsNull(paybackId, teamId, TransactionType.PLAYER_PAYBACK)
                .orElseThrow(PaybackService::paybackNotFound);
        Long playerId = payback.getUserEntity().getId();
        BigDecimal amount = payback.getAmount();

        lockUsers(playerId, captainId);
        if (transactionRepository.markDeleted(paybackId, userRepository.getReferenceById(captainId), Instant.now()) == 0) {
            throw paybackNotFound();
        }
        userRepository.addToBalance(playerId, amount);
        teamRepository.addToFundBalance(teamId, amount);
        return new PaybackDeletedResponse(playerId,
                userRepository.findBalance(playerId), teamRepository.findFundBalance(teamId));
    }

    // Both rows up front and in id order, like confirming a game. The ledger row also points at the captain, so
    // taking that lock later could deadlock with a confirm. The team row always comes last.
    private void lockUsers(Long playerId, Long captainId) {
        userRepository.lockBalances(new HashSet<>(List.of(playerId, captainId)));
    }

    private static LocalDate paidOn(LocalDate requested) {
        LocalDate today = LocalDate.now(GameTime.TEAM_ZONE);
        if (requested == null) {
            return today;
        }
        if (requested.isAfter(today)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The date can't be in the future");
        }
        return requested;
    }

    private static String note(String requested) {
        if (requested == null || requested.isBlank()) {
            return null;
        }
        String note = requested.strip();
        if (note.length() > MAX_NOTE_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Note can have at most " + MAX_NOTE_LENGTH + " characters");
        }
        return note;
    }

    private static ResponseStatusException paybackNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Payback not found");
    }
}
