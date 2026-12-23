package com.mikey.gongsoccer.modules.game.controller;

import com.mikey.gongsoccer.common.dto.PageResponse;
import com.mikey.gongsoccer.modules.game.dto.request.ConfirmGameRequest;
import com.mikey.gongsoccer.modules.game.dto.request.GameRequest;
import com.mikey.gongsoccer.modules.game.dto.response.GameDetailResponse;
import com.mikey.gongsoccer.modules.game.dto.response.GameResponse;
import com.mikey.gongsoccer.modules.game.service.GameService;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Captain-only (SecurityConfig: /api/captain/** requires ROLE_CAPTAIN; GameService also checks the team)
@RestController
@RequestMapping("/api/captain/games")
@RequiredArgsConstructor
public class CaptainGameController {
    private final GameService gameService;

    // The team's past games the captain wasn't in, newest first
    @GetMapping("/not-joined")
    public ResponseEntity<PageResponse<GameResponse>> notJoined(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(gameService.notJoined(principal.getId(), page, size));
    }

    @PostMapping
    public ResponseEntity<GameDetailResponse> create(
            @RequestBody(required = false) GameRequest request,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.status(HttpStatus.CREATED).body(gameService.create(principal.getId(), request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<GameDetailResponse> update(
            @PathVariable Long id,
            @RequestBody(required = false) GameRequest request,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(gameService.update(principal.getId(), id, request));
    }

    // Settles every fee once: full for those who played, half for a no-show
    @PostMapping("/{id}/confirm")
    public ResponseEntity<GameDetailResponse> confirm(
            @PathVariable Long id,
            @RequestBody(required = false) ConfirmGameRequest request,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(gameService.confirm(principal.getId(), id, request));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<GameDetailResponse> cancel(
            @PathVariable Long id,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(gameService.cancel(principal.getId(), id));
    }
}
