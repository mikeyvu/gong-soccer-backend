package com.mikey.gongsoccer.modules.team.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name="teams")
@DynamicInsert
@DynamicUpdate
public class TeamEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    // Nullable only for teams created before team setup existed (see JoinCodeBackfill)
    @Column(length = 80)
    private String location;

    // Players type this to join; only captains may see it
    @Column(name = "join_code", length = 16, unique = true)
    private String joinCode;

    // Same size as top_up_requests.amount so an approved top-up always fits
    @Column(precision = 12, scale = 2)
    private BigDecimal fundBalance;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
