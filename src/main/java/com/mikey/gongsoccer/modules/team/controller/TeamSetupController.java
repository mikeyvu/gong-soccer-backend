package com.mikey.gongsoccer.modules.team.controller;

import com.mikey.gongsoccer.modules.team.dto.request.CreateTeamRequest;
import com.mikey.gongsoccer.modules.team.dto.request.JoinTeamRequest;
import com.mikey.gongsoccer.modules.team.dto.response.TeamConflictResponse;
import com.mikey.gongsoccer.modules.team.dto.response.TeamSetupResponse;
import com.mikey.gongsoccer.modules.team.service.TeamConflictException;
import com.mikey.gongsoccer.modules.team.service.TeamSetupService;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Any signed-in user, including one with no team yet (SecurityConfig: anyRequest().authenticated())
@RestController
@RequestMapping("/api/teams")
@RequiredArgsConstructor
public class TeamSetupController {
    private final TeamSetupService teamSetupService;

    @PostMapping
    public ResponseEntity<TeamSetupResponse> create(
            @RequestBody(required = false) CreateTeamRequest request,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(teamSetupService.createTeam(principal.getId(), request));
    }

    @PostMapping("/join")
    public ResponseEntity<TeamSetupResponse> join(
            @RequestBody(required = false) JoinTeamRequest request,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(teamSetupService.joinTeam(principal.getId(), request));
    }

    @ExceptionHandler(TeamConflictException.class)
    public ResponseEntity<TeamConflictResponse> conflict(TeamConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new TeamConflictResponse(exception.getReason()));
    }
}
