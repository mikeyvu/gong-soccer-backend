package com.mikey.gongsoccer.modules.topup.controller;

import com.mikey.gongsoccer.common.dto.PageResponse;
import com.mikey.gongsoccer.modules.topup.dto.response.CaptainTopUpResponse;
import com.mikey.gongsoccer.modules.topup.entity.TopUpStatus;
import com.mikey.gongsoccer.modules.topup.service.TopUpService;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Captain-only (see SecurityConfig: /api/captain/** requires ROLE_CAPTAIN)
@RestController
@RequestMapping("/api/captain/top-ups")
@RequiredArgsConstructor
public class TopUpReviewController {
    private final TopUpService topUpService;

    @GetMapping
    public ResponseEntity<PageResponse<CaptainTopUpResponse>> list(
            @RequestParam(defaultValue = "PENDING") TopUpStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "5") int size,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(topUpService.listByStatus(principal.getId(), status, page, size));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<CaptainTopUpResponse> approve(
            @PathVariable Long id,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(topUpService.approve(id, principal.getId()));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<CaptainTopUpResponse> reject(
            @PathVariable Long id,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(topUpService.reject(id, principal.getId()));
    }
}
