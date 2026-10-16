package com.mikey.gongsoccer.modules.topup.entity;

import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Entity
@Table(name = "top_up_requests", indexes = @Index(name = "idx_top_up_requests_user_id", columnList = "user_id"))
public class TopUpRequestEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity userEntity;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TopUpStatus status;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    // Set when a captain approves or rejects the request
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private UserEntity reviewedBy;

    private Instant reviewedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }
}
