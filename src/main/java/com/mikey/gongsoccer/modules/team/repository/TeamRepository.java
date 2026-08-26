package com.mikey.gongsoccer.modules.team.repository;

import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TeamRepository extends JpaRepository<TeamEntity, Long> {
    Optional<TeamEntity> findTeamEntitiesById(Long id);
}