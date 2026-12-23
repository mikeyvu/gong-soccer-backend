package com.mikey.gongsoccer.modules.game.repository;

import com.mikey.gongsoccer.modules.game.entity.Attendance;
import com.mikey.gongsoccer.modules.game.entity.GameRegistrationEntity;
import com.mikey.gongsoccer.modules.game.entity.RegistrationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GameRegistrationRepository extends JpaRepository<GameRegistrationEntity, Long> {
    Optional<GameRegistrationEntity> findByGame_IdAndUser_Id(Long gameId, Long userId);

    List<GameRegistrationEntity> findByGame_IdInAndUser_Id(Collection<Long> gameIds, Long userId);

    List<GameRegistrationEntity> findByGame_Id(Long gameId);

    long countByGame_IdAndStatus(Long gameId, RegistrationStatus status);

    long countByGame_IdAndStatusAndQueueKeyLessThan(Long gameId, RegistrationStatus status, Long queueKey);

    List<GameRegistrationEntity> findByGame_IdAndStatusOrderByRegisteredAtDescIdDesc(Long gameId, RegistrationStatus status);

    List<GameRegistrationEntity> findByGame_IdAndStatusOrderByQueueKeyAscIdAsc(Long gameId, RegistrationStatus status);

    @Query("""
            select min(r.queueKey) from GameRegistrationEntity r
            where r.game.id = :gameId and r.status = com.mikey.gongsoccer.modules.game.entity.RegistrationStatus.WAITLISTED
            """)
    Long findMinQueueKey(@Param("gameId") Long gameId);

    @Query("""
            select max(r.queueKey) from GameRegistrationEntity r
            where r.game.id = :gameId and r.status = com.mikey.gongsoccer.modules.game.entity.RegistrationStatus.WAITLISTED
            """)
    Long findMaxQueueKey(@Param("gameId") Long gameId);

    // [gameId, status, count] for a page of games
    @Query("""
            select r.game.id, r.status, count(r) from GameRegistrationEntity r
            where r.game.id in :gameIds group by r.game.id, r.status
            """)
    List<Object[]> countByGameAndStatus(@Param("gameIds") Collection<Long> gameIds);

    // [gameId, how many played] for a page of games. Games nobody played have no row.
    @Query("""
            select r.game.id, count(r) from GameRegistrationEntity r
            where r.game.id in :gameIds
              and r.attendance = com.mikey.gongsoccer.modules.game.entity.Attendance.PLAYED
            group by r.game.id
            """)
    List<Object[]> countPlayedByGame(@Param("gameIds") Collection<Long> gameIds);

    // Projection: loading user entities would also load their eager memberships
    @Query("""
            select new com.mikey.gongsoccer.modules.game.repository.RegistrationRow(
                u.id, u.email, p.fullName, p.avatar, r.status, r.registeredAt, r.joinedAt, r.queueKey, r.feeCharged,
                r.attendance)
            from GameRegistrationEntity r
            join r.user u
            left join UserProfileEntity p on p.userId = u.id
            where r.game.id = :gameId
            """)
    List<RegistrationRow> findRows(@Param("gameId") Long gameId);

    // [games played, sum of fees] over the caller's games that went ahead: still registered, not cancelled, start
    // passed. No-shows aren't counted as played, but the fee they paid is in the sum.
    @Query("""
            select coalesce(sum(case when r.attendance = com.mikey.gongsoccer.modules.game.entity.Attendance.NO_SHOW
                                     then 0 else 1 end), 0),
                   coalesce(sum(r.feeCharged), 0)
            from GameRegistrationEntity r join r.game g
            where r.user.id = :userId
              and r.status = com.mikey.gongsoccer.modules.game.entity.RegistrationStatus.REGISTERED
              and g.status = com.mikey.gongsoccer.modules.game.entity.GameStatus.SCHEDULED
              and g.startsAt <= :now
            """)
    Object[] findPlayedTotals(@Param("userId") Long userId, @Param("now") Instant now);

    // The caller's games that are over: played (startsAt passed) or cancelled, that they had a spot in
    @EntityGraph(attributePaths = "game")
    @Query(value = """
            select r from GameRegistrationEntity r join r.game g
            where r.user.id = :userId
              and r.status in (com.mikey.gongsoccer.modules.game.entity.RegistrationStatus.REGISTERED,
                               com.mikey.gongsoccer.modules.game.entity.RegistrationStatus.WITHDRAWN)
              and (g.status = com.mikey.gongsoccer.modules.game.entity.GameStatus.CANCELLED or g.startsAt <= :now)
            order by g.startsAt desc, g.id desc
            """,
            countQuery = """
            select count(r) from GameRegistrationEntity r join r.game g
            where r.user.id = :userId
              and r.status in (com.mikey.gongsoccer.modules.game.entity.RegistrationStatus.REGISTERED,
                               com.mikey.gongsoccer.modules.game.entity.RegistrationStatus.WITHDRAWN)
              and (g.status = com.mikey.gongsoccer.modules.game.entity.GameStatus.CANCELLED or g.startsAt <= :now)
            """)
    Page<GameRegistrationEntity> findHistory(@Param("userId") Long userId, @Param("now") Instant now, Pageable pageable);

    // The part of findHistory that is PLAYED or NO_SHOW. No attendance yet (not confirmed) counts as PLAYED.
    @EntityGraph(attributePaths = "game")
    @Query(value = """
            select r from GameRegistrationEntity r join r.game g
            where r.user.id = :userId
              and r.status = com.mikey.gongsoccer.modules.game.entity.RegistrationStatus.REGISTERED
              and g.status = com.mikey.gongsoccer.modules.game.entity.GameStatus.SCHEDULED
              and g.startsAt <= :now
              and coalesce(r.attendance, com.mikey.gongsoccer.modules.game.entity.Attendance.PLAYED) = :outcome
            order by g.startsAt desc, g.id desc
            """,
            countQuery = """
            select count(r) from GameRegistrationEntity r join r.game g
            where r.user.id = :userId
              and r.status = com.mikey.gongsoccer.modules.game.entity.RegistrationStatus.REGISTERED
              and g.status = com.mikey.gongsoccer.modules.game.entity.GameStatus.SCHEDULED
              and g.startsAt <= :now
              and coalesce(r.attendance, com.mikey.gongsoccer.modules.game.entity.Attendance.PLAYED) = :outcome
            """)
    Page<GameRegistrationEntity> findHistoryByOutcome(@Param("userId") Long userId, @Param("now") Instant now,
                                                      @Param("outcome") Attendance outcome, Pageable pageable);
}
