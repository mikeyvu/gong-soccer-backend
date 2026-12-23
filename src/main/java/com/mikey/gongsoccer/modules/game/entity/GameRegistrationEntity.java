package com.mikey.gongsoccer.modules.game.entity;

import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.Instant;

// One row per player per game
@Data
@Entity
@Table(name = "game_registrations",
        uniqueConstraints = @UniqueConstraint(columnNames = {"game_id", "user_id"}),
        indexes = @Index(name = "idx_game_registrations_user_id", columnList = "user_id"))
public class GameRegistrationEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private GameEntity game;

    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RegistrationStatus status;

    // Set when the player gets a spot (on register or promotion). Kept after a withdraw, for history.
    private Instant registeredAt;

    // Set while on the wait list
    private Instant joinedAt;

    // Wait-list order, lowest first. Players moved down by a smaller maxPlayers get keys below the current minimum.
    private Long queueKey;

    // Null until the captain confirms who played
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private Attendance attendance;

    // What this player has paid for this game and not had refunded. Held (pending) from registering or joining
    // the wait list until the captain confirms. Wait-listed rows from before that rule hold 0.
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal feeCharged = BigDecimal.ZERO;
}
