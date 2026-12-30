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
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GameRepository extends JpaRepository<GameEntity, Long> {
    List<GameEntity> findByTeamEntity_IdAndStatusAndStartsAtAfterOrderByStartsAtAscIdAsc(
            Long teamId, GameStatus status, Instant after);

    List<GameEntity> findTop50ByTeamEntity_IdAndStatusAndStartsAtLessThanEqualOrderByStartsAtDescIdDesc(
            Long teamId, GameStatus status, Instant now);

    // One member's past games in their team: started, not cancelled, start in [from, before), with one of these outcomes
    // (GameOutcome names, the same rule as GameOutcome.of). A registration without a spot counts as none.
    String PAST_GAMES = """
            from GameEntity g
            left join GameRegistrationEntity r on r.game = g and r.user.id = :userId
              and r.status = com.mikey.gongsoccer.modules.game.entity.RegistrationStatus.REGISTERED
            where g.teamEntity.id = :teamId
              and g.status = com.mikey.gongsoccer.modules.game.entity.GameStatus.SCHEDULED
              and g.startsAt <= :now
              and g.startsAt >= :from and g.startsAt < :before
              and (case when r.id is null then 'NOT_JOINED'
                        when r.attendance = com.mikey.gongsoccer.modules.game.entity.Attendance.NO_SHOW then 'NO_SHOW'
                        else 'PLAYED' end) in :outcomes
            """;

    // The pageable's sort sets the order
    @Query(value = "select new com.mikey.gongsoccer.modules.game.repository.PastGameRow(g, r) " + PAST_GAMES,
            countQuery = "select count(g) " + PAST_GAMES)
    Page<PastGameRow> findPastGames(@Param("teamId") Long teamId, @Param("userId") Long userId,
                                    @Param("now") Instant now, @Param("from") Instant from,
                                    @Param("before") Instant before, @Param("outcomes") Collection<String> outcomes,
                                    Pageable pageable);

    // Every change to a game's players happens under this lock: registering, withdrawing, editing, cancelling, confirming
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from GameEntity g where g.id = :id")
    Optional<GameEntity> findByIdForUpdate(@Param("id") Long id);
}
