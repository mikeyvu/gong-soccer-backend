package com.mikey.gongsoccer.modules.topup.repository;

import com.mikey.gongsoccer.modules.topup.entity.TopUpRequestEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TopUpRequestRepository extends JpaRepository<TopUpRequestEntity, Long> {
    List<TopUpRequestEntity> findByUserEntity_IdOrderByCreatedAtDescIdDesc(Long userId);

    @EntityGraph(attributePaths = "userEntity")
    Page<TopUpRequestEntity> findByStatus(TopUpStatus status, Pageable pageable);

    // Row lock so two captains can't review the same request at once (double credit)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TopUpRequestEntity t where t.id = :id")
    Optional<TopUpRequestEntity> findByIdForUpdate(@Param("id") Long id);
}
