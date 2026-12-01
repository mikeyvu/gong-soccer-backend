package com.mikey.gongsoccer.modules.team.service;

import com.mikey.gongsoccer.modules.team.dto.request.CreateTeamRequest;
import com.mikey.gongsoccer.modules.team.dto.request.JoinTeamRequest;
import com.mikey.gongsoccer.modules.team.dto.response.TeamConflictResponse;
import com.mikey.gongsoccer.modules.team.dto.response.TeamSetupResponse;
import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.team.entity.TeamMembershipEntity;
import com.mikey.gongsoccer.modules.team.repository.TeamMembershipRepository;
import com.mikey.gongsoccer.modules.team.repository.TeamRepository;
import com.mikey.gongsoccer.modules.user.entity.RoleEntity;
import com.mikey.gongsoccer.modules.user.repository.RoleRepository;
import com.mikey.gongsoccer.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;

// Create or join a team. One team per user for now: a user already on a team gets 409.
// The token stays the same: roles are re-read from the database on every request.
@Service
@RequiredArgsConstructor
public class TeamSetupService {
    private static final String CAPTAIN_ROLE = "ROLE_CAPTAIN";
    private static final String PLAYER_ROLE = "ROLE_PLAYER";
    private static final int MAX_NAME_LENGTH = 60;
    private static final int MAX_LOCATION_LENGTH = 80;

    private final TeamRepository teamRepository;
    private final TeamMembershipRepository teamMembershipRepository;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final JoinCodeGenerator joinCodeGenerator;

    @Transactional
    public TeamSetupResponse createTeam(Long userId, CreateTeamRequest request) {
        String name = requireText(request == null ? null : request.name(), "Name", MAX_NAME_LENGTH);
        String location = requireText(request.location(), "Location", MAX_LOCATION_LENGTH);

        userRepository.lockById(userId);
        if (teamMembershipRepository.existsByUserEntity_Id(userId)) {
            throw new TeamConflictException(TeamConflictResponse.ALREADY_IN_A_TEAM);
        }

        TeamEntity team = new TeamEntity();
        team.setName(name);
        team.setLocation(location);
        team.setFundBalance(BigDecimal.ZERO);
        team.setJoinCode(joinCodeGenerator.generateUnique());
        teamRepository.save(team);

        addMembership(userId, team, CAPTAIN_ROLE);
        return toResponse(team, CAPTAIN_ROLE, true);
    }

    @Transactional
    public TeamSetupResponse joinTeam(Long userId, JoinTeamRequest request) {
        String joinCode = JoinCodeGenerator.normalize(request == null ? null : request.joinCode());
        if (joinCode == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Join code is required");
        }
        TeamEntity team = teamRepository.findByJoinCode(joinCode)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found"));

        userRepository.lockById(userId);
        teamMembershipRepository.findFirstByUserEntity_Id(userId).ifPresent(existing -> {
            boolean sameTeam = existing.getTeamEntity().getId().equals(team.getId());
            throw new TeamConflictException(sameTeam
                    ? TeamConflictResponse.ALREADY_MEMBER
                    : TeamConflictResponse.ALREADY_IN_A_TEAM);
        });

        addMembership(userId, team, PLAYER_ROLE);
        return toResponse(team, PLAYER_ROLE, false);
    }

    private void addMembership(Long userId, TeamEntity team, String roleName) {
        RoleEntity role = roleRepository.findRoleEntitiesByName(roleName)
                .orElseThrow(() -> new IllegalStateException(roleName + " role not found"));
        TeamMembershipEntity membership = new TeamMembershipEntity();
        membership.setUserEntity(userRepository.getReferenceById(userId));
        membership.setTeamEntity(team);
        membership.setRoleEntity(role);
        teamMembershipRepository.save(membership);
    }

    private static String requireText(String value, String field, int maxLength) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required");
        }
        if (trimmed.length() > maxLength) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    field + " must be at most " + maxLength + " characters");
        }
        return trimmed;
    }

    // Roles go out without the ROLE_ prefix ("CAPTAIN", "PLAYER"), as the frontend contract shows
    private static TeamSetupResponse toResponse(TeamEntity team, String roleName, boolean includeJoinCode) {
        return new TeamSetupResponse(
                new TeamSetupResponse.Team(team.getId(), team.getName(), team.getLocation(),
                        includeJoinCode ? team.getJoinCode() : null),
                roleName.substring("ROLE_".length()));
    }
}
