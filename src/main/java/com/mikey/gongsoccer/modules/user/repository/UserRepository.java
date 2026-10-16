package com.mikey.gongsoccer.modules.user.repository;

import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, Long> {
    Optional<UserEntity> findUserEntitiesByEmail(String email);

    // Atomic increment so concurrent approvals can't overwrite each other
    @Modifying
    @Query("update UserEntity u set u.balance = coalesce(u.balance, 0) + :amount where u.id = :userId")
    int addToBalance(@Param("userId") Long userId, @Param("amount") BigDecimal amount);
}
