package com.mikey.gongsoccer.modules.team.repository;

import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface TeamRepository extends JpaRepository<TeamEntity, Long> {
    Optional<TeamEntity> findTeamEntitiesById(Long id);

    Optional<TeamEntity> findByJoinCode(String joinCode);

    boolean existsByJoinCode(String joinCode);

    List<TeamEntity> findByJoinCodeIsNull();

    // Atomic increment so concurrent approvals can't overwrite each other
    @Modifying
    @Query("update TeamEntity t set t.fundBalance = coalesce(t.fundBalance, 0) + :amount where t.id = :teamId")
    int addToFundBalance(@Param("teamId") Long teamId, @Param("amount") BigDecimal amount);

    // Takes the amount only if the fund covers it; returns 0 (nothing changed) otherwise
    @Modifying
    @Query("""
            update TeamEntity t set t.fundBalance = coalesce(t.fundBalance, 0) - :amount
            where t.id = :teamId and coalesce(t.fundBalance, 0) >= :amount
            """)
    int subtractFromFundIfCovered(@Param("teamId") Long teamId, @Param("amount") BigDecimal amount);

    // Reads the stored value, including changes made by the bulk updates above
    @Query("select coalesce(t.fundBalance, 0) from TeamEntity t where t.id = :teamId")
    BigDecimal findFundBalance(@Param("teamId") Long teamId);
}
