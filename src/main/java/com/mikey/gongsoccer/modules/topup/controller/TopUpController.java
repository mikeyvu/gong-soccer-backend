package com.mikey.gongsoccer.modules.topup.controller;

import com.mikey.gongsoccer.modules.topup.dto.request.CreateTopUpRequest;
import com.mikey.gongsoccer.modules.topup.dto.response.TopUpResponse;
import com.mikey.gongsoccer.modules.topup.service.TopUpService;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/user/top-ups")
@RequiredArgsConstructor
public class TopUpController {
    private final TopUpService topUpService;

    // User is always taken from the token, never from the request body
    @PostMapping
    public ResponseEntity<TopUpResponse> create(
            @RequestBody CreateTopUpRequest request,
            @AuthenticationPrincipal UserEntity principal) {
        // TODO: send the request to the captain side for approval once the approval flow exists
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(topUpService.create(principal.getId(), request.amount()));
    }

    @GetMapping
    public ResponseEntity<List<TopUpResponse>> list(@AuthenticationPrincipal UserEntity principal) {
        return ResponseEntity.ok(topUpService.listForUser(principal.getId()));
    }
}
