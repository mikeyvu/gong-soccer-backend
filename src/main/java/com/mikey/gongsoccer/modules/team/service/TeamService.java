package com.mikey.gongsoccer.modules.team.service;

import com.mikey.gongsoccer.modules.team.dto.response.CaptainTeamResponse;
import com.mikey.gongsoccer.modules.team.dto.response.TeamFundBalanceResponse;
import com.mikey.gongsoccer.modules.team.dto.response.TeamMemberResponse;
import com.mikey.gongsoccer.modules.team.dto.response.TeamPlayerResponse;
import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.team.repository.TeamMembershipRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TeamService {
    private static final String ROLE_PREFIX = "ROLE_";
    private static final String CAPTAIN_ROLE = "ROLE_CAPTAIN";
    private static final String PLAYER_ROLE = "ROLE_PLAYER";

    private final TeamMembershipRepository teamMembershipRepository;

    // Only one team for now: the team is the one the user is captain of
    public TeamEntity getCaptainTeam(Long userId) {
        return teamMembershipRepository.findFirstByUserEntity_IdAndRoleEntity_Name(userId, CAPTAIN_ROLE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found"))
                .getTeamEntity();
    }

    // Same team as getCaptainTeam, in one scalar query
    public Long getCaptainTeamId(Long userId) {
        return teamMembershipRepository.findTeamIdsByRole(userId, CAPTAIN_ROLE).stream()
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found"));
    }

    public boolean isMember(Long userId, Long teamId) {
        return teamMembershipRepository.existsByUserEntity_IdAndTeamEntity_Id(userId, teamId);
    }

    // Only captains reach this (/api/captain/**), so the join code is safe to return
    public CaptainTeamResponse getTeamInfo(Long userId) {
        TeamEntity team = getCaptainTeam(userId);
        return new CaptainTeamResponse(team.getId(), team.getName(), team.getLocation(), team.getJoinCode());
    }

    public boolean hasTeam(Long userId) {
        return teamMembershipRepository.existsByUserEntity_Id(userId);
    }

    public TeamFundBalanceResponse getFundBalance(Long userId) {
        TeamEntity team = getCaptainTeam(userId);
        BigDecimal fundBalance = team.getFundBalance() != null ? team.getFundBalance() : BigDecimal.ZERO;
        return new TeamFundBalanceResponse(team.getId(), fundBalance);
    }

    // One member of the captain's own team, with contact details. Anyone else is reported as not found.
    public TeamMemberResponse getTeamMember(Long captainId, Long userId) {
        TeamMemberResponse member = teamMembershipRepository
                .findTeamMember(getCaptainTeamId(captainId), userId, List.of(PLAYER_ROLE, CAPTAIN_ROLE)).stream()
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Player not found"));
        if (member.getBalance() == null) {
            member.setBalance(BigDecimal.ZERO);
        }
        if (member.getHeldAmount() == null) {
            member.setHeldAmount(BigDecimal.ZERO);
        }
        member.setRole(member.getRole().substring(ROLE_PREFIX.length()));
        return member;
    }

    // Players and the captain; other roles (e.g. spectators) are left out
    public List<TeamPlayerResponse> getTeamPlayers(Long userId) {
        TeamEntity team = getCaptainTeam(userId);
        List<TeamPlayerResponse> players = teamMembershipRepository
                .findTeamPlayers(team.getId(), List.of(PLAYER_ROLE, CAPTAIN_ROLE));
        players.forEach(player -> {
            if (player.getBalance() == null) {
                player.setBalance(BigDecimal.ZERO);
            }
            if (player.getHeldAmount() == null) {
                player.setHeldAmount(BigDecimal.ZERO);
            }
            player.setRole(player.getRole().substring(ROLE_PREFIX.length()));
        });
        return players.stream()
                .sorted(Comparator.comparing(
                        (TeamPlayerResponse player) -> player.getFullName() != null ? player.getFullName() : player.getEmail(),
                        String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}
