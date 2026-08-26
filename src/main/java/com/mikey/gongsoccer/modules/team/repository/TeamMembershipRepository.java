package com.mikey.gongsoccer.modules.team.repository;

import com.mikey.gongsoccer.modules.team.entity.TeamMembershipEntity;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TeamMembershipRepository extends JpaRepository<TeamMembershipEntity, Long> {
    List<TeamMembershipEntity> findByUserEntity(UserEntity userEntity);
}
