package com.mikey.gongsoccer.modules.game.controller;

import com.mikey.gongsoccer.common.dto.PageResponse;
import com.mikey.gongsoccer.modules.game.dto.response.GameDetailResponse;
import com.mikey.gongsoccer.modules.game.dto.response.GameResponse;
import com.mikey.gongsoccer.modules.game.dto.response.PastGameResponse;
import com.mikey.gongsoccer.modules.game.dto.response.RegisterResponse;
import com.mikey.gongsoccer.modules.game.dto.response.WithdrawResponse;
import com.mikey.gongsoccer.modules.game.entity.GameOutcome;
import com.mikey.gongsoccer.modules.game.service.GameService;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

// Any member of the caller's team, captains included. The team comes from the token's user.
@RestController
@RequestMapping("/api/games")
@RequiredArgsConstructor
public class GameController {
    private final GameService gameService;

    // UPCOMING: scheduled and in the future, soonest first. CANCELLED: cancelled games still in the future.
    // PLAYED: games that have started, newest first, at most 50.
    @GetMapping
    public ResponseEntity<List<GameResponse>> list(
            @RequestParam(defaultValue = "UPCOMING") GameService.ListFilter status,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(gameService.list(principal.getId(), status));
    }

    // Past games for the Game history screen. Only captains also get the team games they had no spot in (NOT_JOINED).
    // from and to are inclusive dates in the team's time zone.
    @GetMapping("/history")
    public ResponseEntity<PageResponse<PastGameResponse>> pastGames(
            @RequestParam(required = false) GameOutcome outcome,
            @RequestParam(defaultValue = "NEWEST") GameService.HistorySort sort,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "5") int size,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(gameService.pastGames(principal.getId(), outcome, sort, from, to, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<GameDetailResponse> detail(
            @PathVariable Long id,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(gameService.detail(principal.getId(), id));
    }

    @PostMapping("/{id}/register")
    public ResponseEntity<RegisterResponse> register(
            @PathVariable Long id,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(gameService.register(principal.getId(), id));
    }

    @PostMapping("/{id}/withdraw")
    public ResponseEntity<WithdrawResponse> withdraw(
            @PathVariable Long id,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(gameService.withdraw(principal.getId(), id));
    }
}
