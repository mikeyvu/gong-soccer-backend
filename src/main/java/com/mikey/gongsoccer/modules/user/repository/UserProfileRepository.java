package com.mikey.gongsoccer.modules.user.repository;

import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import com.mikey.gongsoccer.modules.user.entity.UserProfileEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserProfileRepository extends JpaRepository<UserProfileEntity, Long> {
    boolean existsByUserEntity(UserEntity userEntity);

    // Empty when the user has no profile yet
    @Query("select p.fullName from UserProfileEntity p where p.userId = :userId")
    Optional<String> findFullName(@Param("userId") Long userId);
}
