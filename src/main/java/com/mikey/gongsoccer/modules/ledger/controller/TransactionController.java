package com.mikey.gongsoccer.modules.ledger.controller;

import com.mikey.gongsoccer.common.dto.PageResponse;
import com.mikey.gongsoccer.modules.game.service.GameService;
import com.mikey.gongsoccer.modules.ledger.dto.MoneyFilter;
import com.mikey.gongsoccer.modules.ledger.dto.TransactionResponse;
import com.mikey.gongsoccer.modules.ledger.service.TransactionService;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

// Captain-only (see SecurityConfig: /api/captain/** requires ROLE_CAPTAIN)
@RestController
@RequestMapping("/api/captain/transactions")
@RequiredArgsConstructor
public class TransactionController {
    private final TransactionService transactionService;

    // from and to are inclusive dates in the team's time zone
    @GetMapping
    public ResponseEntity<PageResponse<TransactionResponse>> list(
            @RequestParam(required = false) MoneyFilter type,
            @RequestParam(defaultValue = "NEWEST") GameService.HistorySort sort,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "5") int size,
            @AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(transactionService.list(principal.getId(), type, sort, from, to, page, size));
    }
}
