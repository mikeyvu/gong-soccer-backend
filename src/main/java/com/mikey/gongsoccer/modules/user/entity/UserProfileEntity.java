package com.mikey.gongsoccer.modules.user.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.time.LocalDate;

@Data
@Entity
@Table(name = "user_profile")
public class UserProfileEntity {
    @Id
    private Long userId;

    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @OneToOne(cascade = CascadeType.ALL)
    @MapsId
    @JoinColumn(name = "user_id")
    private UserEntity userEntity;

    @Column(nullable = false)
    private String fullName;

    private String phone;
    private LocalDate dateOfBirth;
    private String avatar;
}