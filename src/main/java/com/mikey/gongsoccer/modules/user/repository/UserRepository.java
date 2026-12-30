package com.mikey.gongsoccer.modules.user.repository;

import com.mikey.gongsoccer.modules.user.dto.response.UserProfileResponse;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, Long> {
    Optional<UserEntity> findUserEntitiesByEmail(String email);

    // Projection: loading the profile entity would also load the user's eager memberships
    @Query("""
            select new com.mikey.gongsoccer.modules.user.dto.response.UserProfileResponse(
                u.id, u.email, p.fullName, p.avatar)
            from UserEntity u
            left join UserProfileEntity p on p.userId = u.id
            where u.id = :userId
            """)
    Optional<UserProfileResponse> findProfile(@Param("userId") Long userId);

    // Row lock on the user (native, so the eager memberships aren't joined into the FOR UPDATE).
    // Serializes one user's team create/join requests so a double submit can't make two memberships.
    @Query(value = "select id from users where id = :userId for update", nativeQuery = true)
    Long lockById(@Param("userId") Long userId);

    // [id, balance] of each user, locked in id order so two games settling at once can't deadlock
    @Query(value = "select id, coalesce(balance, 0) from users where id in (:userIds) order by id for update",
            nativeQuery = true)
    List<Object[]> lockBalances(@Param("userIds") Collection<Long> userIds);

    // Atomic increment so concurrent approvals can't overwrite each other
    @Modifying
    @Query("update UserEntity u set u.balance = coalesce(u.balance, 0) + :amount where u.id = :userId")
    int addToBalance(@Param("userId") Long userId, @Param("amount") BigDecimal amount);

    // Takes the amount only if the balance covers it; returns 0 (nothing changed) otherwise
    @Modifying
    @Query("""
            update UserEntity u set u.balance = coalesce(u.balance, 0) - :amount
            where u.id = :userId and coalesce(u.balance, 0) >= :amount
            """)
    int subtractIfCovered(@Param("userId") Long userId, @Param("amount") BigDecimal amount);

    // Reads the stored value, including changes made by the bulk updates above
    @Query("select coalesce(u.balance, 0) from UserEntity u where u.id = :userId")
    BigDecimal findBalance(@Param("userId") Long userId);
}
