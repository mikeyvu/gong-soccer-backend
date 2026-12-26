package com.mikey.gongsoccer.modules.ledger.controller;

import com.mikey.gongsoccer.modules.ledger.dto.PaybackDeletedResponse;
import com.mikey.gongsoccer.modules.ledger.dto.PaybackRequest;
import com.mikey.gongsoccer.modules.ledger.dto.PaybackResponse;
import com.mikey.gongsoccer.modules.ledger.service.PaybackService;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Captain-only (see SecurityConfig: /api/captain/** requires ROLE_CAPTAIN)
@RestController
@RequestMapping("/api/captain")
@RequiredArgsConstructor
public class PaybackController {
    private final PaybackService paybackService;

    @PostMapping("/team/players/{userId}/paybacks")
    public ResponseEntity<PaybackResponse> record(@AuthenticationPrincipal UserEntity principal,
                                                  @PathVariable Long userId, @RequestBody PaybackRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paybackService.record(principal.getId(), userId, request));
    }

    @DeleteMapping("/paybacks/{id}")
    public ResponseEntity<PaybackDeletedResponse> delete(@AuthenticationPrincipal UserEntity principal,
                                                         @PathVariable Long id) {
        return ResponseEntity.ok(paybackService.delete(principal.getId(), id));
    }
}
