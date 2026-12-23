package com.mikey.gongsoccer.modules.game.repository;

import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.game.entity.GameStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface GameRepository extends JpaRepository<GameEntity, Long> {
    List<GameEntity> findByTeamEntity_IdAndStatusAndStartsAtAfterOrderByStartsAtAscIdAsc(
            Long teamId, GameStatus status, Instant after);

    List<GameEntity> findTop50ByTeamEntity_IdAndStatusAndStartsAtLessThanEqualOrderByStartsAtDescIdDesc(
            Long teamId, GameStatus status, Instant now);

    // The team's games that went ahead without this user: never signed up, withdrew, or only waited
    @Query(value = """
            select g from GameEntity g
            where g.teamEntity.id = :teamId
              and g.status = com.mikey.gongsoccer.modules.game.entity.GameStatus.SCHEDULED
              and g.startsAt <= :now
              and not exists (
                  select r.id from GameRegistrationEntity r
                  where r.game = g and r.user.id = :userId
                    and r.status = com.mikey.gongsoccer.modules.game.entity.RegistrationStatus.REGISTERED)
            order by g.startsAt desc, g.id desc
            """,
            countQuery = """
            select count(g) from GameEntity g
            where g.teamEntity.id = :teamId
              and g.status = com.mikey.gongsoccer.modules.game.entity.GameStatus.SCHEDULED
              and g.startsAt <= :now
              and not exists (
                  select r.id from GameRegistrationEntity r
                  where r.game = g and r.user.id = :userId
                    and r.status = com.mikey.gongsoccer.modules.game.entity.RegistrationStatus.REGISTERED)
            """)
    Page<GameEntity> findNotJoined(@Param("teamId") Long teamId, @Param("userId") Long userId,
                                   @Param("now") Instant now, Pageable pageable);

    // Every change to a game's players happens under this lock: registering, withdrawing, editing, cancelling, confirming
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from GameEntity g where g.id = :id")
    Optional<GameEntity> findByIdForUpdate(@Param("id") Long id);
}
