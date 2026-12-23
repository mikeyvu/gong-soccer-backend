package com.mikey.gongsoccer.modules.game.controller;

import com.mikey.gongsoccer.modules.game.dto.response.GameHistoryResponse;
import com.mikey.gongsoccer.modules.game.entity.Attendance;
import com.mikey.gongsoccer.modules.game.service.GameService;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user/games/history")
@RequiredArgsConstructor
public class GameHistoryController {
    private final GameService gameService;

    // outcome keeps only PLAYED (including games not confirmed yet) or NO_SHOW games; without it, everything
    @GetMapping
    public ResponseEntity<GameHistoryResponse> history(
            @RequestParam(required = false) Attendance outcome,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(gameService.history(principal.getId(), outcome, page, size));
    }
}
