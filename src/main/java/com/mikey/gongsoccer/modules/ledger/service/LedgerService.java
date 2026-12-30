package com.mikey.gongsoccer.modules.ledger.service;

import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.ledger.entity.TransactionEntity;
import com.mikey.gongsoccer.modules.ledger.entity.TransactionType;
import com.mikey.gongsoccer.modules.ledger.repository.TransactionRepository;
import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpRequestEntity;
import com.mikey.gongsoccer.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class LedgerService {
    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;

    // Called inside the caller's transaction, next to the balance change it records
    public void recordGameMovement(GameEntity game, Long userId, TransactionType type, BigDecimal amount, Instant at) {
        if (amount == null || amount.signum() <= 0) {
            return;
        }
        TransactionEntity transaction = new TransactionEntity();
        transaction.setTeamEntity(game.getTeamEntity());
        transaction.setUserEntity(userRepository.getReferenceById(userId));
        transaction.setGameEntity(game);
        transaction.setType(type);
        transaction.setAmount(amount);
        transaction.setOccurredAt(at);
        transactionRepository.save(transaction);
    }

    // Called inside the approval's transaction. The request is already marked as reviewed.
    public void recordTopUp(TeamEntity team, TopUpRequestEntity request) {
        TransactionEntity transaction = new TransactionEntity();
        transaction.setTeamEntity(team);
        transaction.setUserEntity(request.getUserEntity());
        transaction.setTopUpRequest(request);
        transaction.setRecordedBy(request.getReviewedBy());
        transaction.setType(TransactionType.TOP_UP);
        transaction.setAmount(request.getAmount());
        transaction.setOccurredAt(request.getReviewedAt());
        transactionRepository.save(transaction);
    }
}
