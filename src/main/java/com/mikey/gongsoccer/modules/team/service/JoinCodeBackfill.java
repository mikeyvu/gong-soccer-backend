package com.mikey.gongsoccer.modules.team.service;

import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.team.repository.TeamRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// Gives a join code to teams created before join codes existed. Safe to run on every start.
@Slf4j
@Component
@RequiredArgsConstructor
public class JoinCodeBackfill implements ApplicationRunner {
    private final TeamRepository teamRepository;
    private final JoinCodeGenerator joinCodeGenerator;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<TeamEntity> teams = teamRepository.findByJoinCodeIsNull();
        for (TeamEntity team : teams) {
            team.setJoinCode(joinCodeGenerator.generateUnique());
            // Flush each one so the next existsByJoinCode check sees it
            teamRepository.saveAndFlush(team);
        }
        if (!teams.isEmpty()) {
            log.info("Assigned join codes to {} team(s)", teams.size());
        }
    }
}
