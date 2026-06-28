package com.mikey.gongsoccer.team.repository;

import com.mikey.gongsoccer.team.entity.TeamEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TeamRepository extends JpaRepository<TeamEntity, Long> {
    Optional<TeamEntity> findTeamEntitiesById(Long id);
}