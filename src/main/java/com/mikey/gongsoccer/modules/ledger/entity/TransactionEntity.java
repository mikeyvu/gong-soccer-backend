package com.mikey.gongsoccer.modules.ledger.entity;

import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpRequestEntity;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

// One row per money movement on a player's balance or the team fund. The Transactions screen reads these rows.
// The team fund is cash the club holds, so game fees and refunds don't change it. Top-ups, paybacks and expenses are
// cash coming in and leaving, so they do.
@Data
@Entity
@Table(name = "transactions", indexes = {
        @Index(name = "idx_transactions_team_occurred", columnList = "team_id, occurred_at"),
        @Index(name = "idx_transactions_user_id", columnList = "user_id")})
public class TransactionEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private TeamEntity teamEntity;

    // Null for an expense
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private UserEntity userEntity;

    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "game_id")
    private GameEntity gameEntity;

    // Only for TOP_UP. Unique, so a request can't be recorded twice.
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "top_up_request_id", unique = true)
    private TopUpRequestEntity topUpRequest;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TransactionType type;

    // Always positive; the type says which way the money moved
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private Instant occurredAt;

    // The fields below are only set on entries a captain records by hand
    @Column(length = 100)
    private String note;

    // The day the money changed hands, in the team's time zone
    private LocalDate paidOn;

    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recorded_by")
    private UserEntity recordedBy;

    // Set when a captain deletes a wrong entry. Its amounts are already put back, so leave these rows out of
    // every list and total.
    private Instant deletedAt;

    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deleted_by")
    private UserEntity deletedBy;
}
