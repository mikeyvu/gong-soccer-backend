package com.mikey.gongsoccer.modules.game.controller;

import com.mikey.gongsoccer.common.dto.PageResponse;
import com.mikey.gongsoccer.modules.game.dto.response.GameHistoryItem;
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

    @GetMapping
    public ResponseEntity<PageResponse<GameHistoryItem>> history(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(gameService.history(principal.getId(), page, size));
    }
}
