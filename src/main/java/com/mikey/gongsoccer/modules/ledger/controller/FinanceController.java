package com.mikey.gongsoccer.modules.ledger.controller;

import com.mikey.gongsoccer.modules.ledger.dto.FinanceSummaryResponse;
import com.mikey.gongsoccer.modules.ledger.service.FinanceService;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Captain-only (see SecurityConfig: /api/captain/** requires ROLE_CAPTAIN)
@RestController
@RequestMapping("/api/captain/finance")
@RequiredArgsConstructor
public class FinanceController {
    private final FinanceService financeService;

    @GetMapping
    public ResponseEntity<FinanceSummaryResponse> summary(@AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(financeService.summary(principal.getId()));
    }
}
