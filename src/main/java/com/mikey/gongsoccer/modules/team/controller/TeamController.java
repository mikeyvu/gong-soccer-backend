package com.mikey.gongsoccer.modules.team.controller;

import com.mikey.gongsoccer.modules.team.dto.response.CaptainTeamResponse;
import com.mikey.gongsoccer.modules.team.dto.response.TeamFundBalanceResponse;
import com.mikey.gongsoccer.modules.team.dto.response.TeamMemberResponse;
import com.mikey.gongsoccer.modules.team.dto.response.TeamPlayerResponse;
import com.mikey.gongsoccer.modules.team.service.TeamService;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Captain-only (see SecurityConfig: /api/captain/** requires ROLE_CAPTAIN)
@RestController
@RequestMapping("/api/captain/team")
@RequiredArgsConstructor
public class TeamController {
    private final TeamService teamService;

    @GetMapping
    public ResponseEntity<CaptainTeamResponse> team(@AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(teamService.getTeamInfo(principal.getId()));
    }

    @GetMapping("/fund-balance")
    public ResponseEntity<TeamFundBalanceResponse> fundBalance(@AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(teamService.getFundBalance(principal.getId()));
    }

    @GetMapping("/players")
    public ResponseEntity<List<TeamPlayerResponse>> players(@AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(teamService.getTeamPlayers(principal.getId()));
    }

    @GetMapping("/players/{userId}")
    public ResponseEntity<TeamMemberResponse> player(@AuthenticationPrincipal UserEntity principal,
                                                     @PathVariable Long userId) {
        return ResponseEntity.ok(teamService.getTeamMember(principal.getId(), userId));
    }
}
