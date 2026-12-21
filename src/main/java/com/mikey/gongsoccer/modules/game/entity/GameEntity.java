package com.mikey.gongsoccer.modules.game.entity;

import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Entity
@Table(name = "games", indexes = @Index(name = "idx_games_team_starts_at", columnList = "team_id, starts_at"))
public class GameEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private TeamEntity teamEntity;

    // An exact instant (timestamptz); shown in the team's time zone (GameTime)
    @Column(nullable = false)
    private Instant startsAt;

    @Column(nullable = false, length = 80)
    private String location;

    @Column(nullable = false)
    private int maxPlayers;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal fee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private GameStatus status;

    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private UserEntity createdBy;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant cancelledAt;

    // When the captain confirmed who played, which settles every fee. Null until then.
    private Instant confirmedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }
}
