package com.mikey.gongsoccer.modules.ledger.repository;

import com.mikey.gongsoccer.modules.ledger.entity.TransactionEntity;
import com.mikey.gongsoccer.modules.ledger.entity.TransactionType;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;

public interface TransactionRepository extends JpaRepository<TransactionEntity, Long> {
    Optional<TransactionEntity> findByIdAndTeamEntity_IdAndTypeAndDeletedAtIsNull(Long id, Long teamId,
                                                                                  TransactionType type);

    Optional<TransactionEntity> findByIdAndTeamEntity_IdAndTypeInAndDeletedAtIsNull(Long id, Long teamId,
                                                                                    Collection<TransactionType> types);

    // Returns 0 when it was already deleted, so two deletes can't both put the money back
    @Modifying
    @Query("""
            update TransactionEntity t set t.deletedAt = :at, t.deletedBy = :captain
            where t.id = :id and t.deletedAt is null
            """)
    int markDeleted(@Param("id") Long id, @Param("captain") UserEntity captain, @Param("at") Instant at);
}
