package com.mikey.gongsoccer.modules.ledger.controller;

import com.mikey.gongsoccer.modules.ledger.dto.ExpenseDeletedResponse;
import com.mikey.gongsoccer.modules.ledger.dto.ExpenseRequest;
import com.mikey.gongsoccer.modules.ledger.dto.ExpenseResponse;
import com.mikey.gongsoccer.modules.ledger.service.ExpenseService;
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
@RequestMapping("/api/captain/expenses")
@RequiredArgsConstructor
public class ExpenseController {
    private final ExpenseService expenseService;

    @PostMapping
    public ResponseEntity<ExpenseResponse> record(@AuthenticationPrincipal UserEntity principal,
                                                  @RequestBody ExpenseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.record(principal.getId(), request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ExpenseDeletedResponse> delete(@AuthenticationPrincipal UserEntity principal,
                                                         @PathVariable Long id) {
        return ResponseEntity.ok(expenseService.delete(principal.getId(), id));
    }
}
