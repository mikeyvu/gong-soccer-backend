package com.mikey.gongsoccer.modules.team.repository;

import com.mikey.gongsoccer.modules.team.dto.response.TeamMemberResponse;
import com.mikey.gongsoccer.modules.team.dto.response.TeamPlayerResponse;
import com.mikey.gongsoccer.modules.team.entity.TeamMembershipEntity;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TeamMembershipRepository extends JpaRepository<TeamMembershipEntity, Long> {
    List<TeamMembershipEntity> findByUserEntity(UserEntity userEntity);

    Optional<TeamMembershipEntity> findFirstByUserEntity_IdAndRoleEntity_Name(Long userId, String roleName);

    Optional<TeamMembershipEntity> findFirstByUserEntity_Id(Long userId);

    boolean existsByUserEntity_Id(Long userId);

    boolean existsByUserEntity_IdAndTeamEntity_Id(Long userId, Long teamId);

    // Team ids only, without loading memberships and their eager users
    @Query("select tm.teamEntity.id from TeamMembershipEntity tm where tm.userEntity.id = :userId and tm.roleEntity.name = :roleName order by tm.id")
    List<Long> findTeamIdsByRole(@Param("userId") Long userId, @Param("roleName") String roleName);

    // Which of these users are in the team
    @Query("select tm.userEntity.id from TeamMembershipEntity tm where tm.teamEntity.id = :teamId and tm.userEntity.id in :userIds")
    List<Long> findMemberIds(@Param("teamId") Long teamId, @Param("userIds") Collection<Long> userIds);

    // Projection in one query: loading member entities would also load each user's eager memberships (N+1).
    // role comes back as stored, with its ROLE_ prefix
    @Query("""
            select new com.mikey.gongsoccer.modules.team.dto.response.TeamPlayerResponse(
                u.id, u.email, p.fullName, p.avatar, u.balance,
                (select sum(r.feeCharged) from GameRegistrationEntity r join r.game g
                 where r.user.id = u.id and g.teamEntity.id = :teamId and g.confirmedAt is null
                   and g.status = com.mikey.gongsoccer.modules.game.entity.GameStatus.SCHEDULED),
                tm.roleEntity.name)
            from TeamMembershipEntity tm
            join tm.userEntity u
            left join UserProfileEntity p on p.userId = u.id
            where tm.teamEntity.id = :teamId and tm.roleEntity.name in :roleNames
            """)
    List<TeamPlayerResponse> findTeamPlayers(@Param("teamId") Long teamId,
                                             @Param("roleNames") Collection<String> roleNames);

    @Query("""
            select new com.mikey.gongsoccer.modules.team.dto.response.TeamMemberResponse(
                u.id, u.email, p.fullName, p.phone, p.dateOfBirth, p.avatar, u.balance,
                (select sum(r.feeCharged) from GameRegistrationEntity r join r.game g
                 where r.user.id = u.id and g.teamEntity.id = :teamId and g.confirmedAt is null
                   and g.status = com.mikey.gongsoccer.modules.game.entity.GameStatus.SCHEDULED),
                tm.roleEntity.name)
            from TeamMembershipEntity tm
            join tm.userEntity u
            left join UserProfileEntity p on p.userId = u.id
            where tm.teamEntity.id = :teamId and u.id = :userId and tm.roleEntity.name in :roleNames
            order by tm.id
            """)
    List<TeamMemberResponse> findTeamMember(@Param("teamId") Long teamId, @Param("userId") Long userId,
                                            @Param("roleNames") Collection<String> roleNames);
}
