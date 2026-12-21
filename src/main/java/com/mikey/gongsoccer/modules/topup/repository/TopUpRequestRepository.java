package com.mikey.gongsoccer.modules.topup.repository;

import com.mikey.gongsoccer.modules.topup.dto.response.CaptainTopUpResponse;
import com.mikey.gongsoccer.modules.topup.entity.TopUpRequestEntity;
import com.mikey.gongsoccer.modules.topup.entity.TopUpStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    // Projection in one query: loading user entities would also load each user's eager memberships (N+1)
    @Query(value = """
            select new com.mikey.gongsoccer.modules.topup.dto.response.CaptainTopUpResponse(
                t.id, u.id, u.email, p.fullName, t.amount, t.status, t.createdAt, t.reviewedAt)
            from TopUpRequestEntity t
            join t.userEntity u
            left join UserProfileEntity p on p.userId = u.id
            where t.status = :status
            """,
            countQuery = "select count(t) from TopUpRequestEntity t where t.status = :status")
    Page<CaptainTopUpResponse> findCaptainTopUps(@Param("status") TopUpStatus status, Pageable pageable);

    // Row lock so two captains can't review the same request at once (double credit)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TopUpRequestEntity t where t.id = :id")
    Optional<TopUpRequestEntity> findByIdForUpdate(@Param("id") Long id);
}
