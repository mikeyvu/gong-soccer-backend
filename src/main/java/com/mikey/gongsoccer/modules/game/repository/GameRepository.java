package com.mikey.gongsoccer.modules.game.repository;

import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.game.entity.GameStatus;
import jakarta.persistence.LockModeType;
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

    // Every change to a game's players happens under this lock: registering, withdrawing, editing, cancelling, confirming
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from GameEntity g where g.id = :id")
    Optional<GameEntity> findByIdForUpdate(@Param("id") Long id);
}
