package com.mikey.gongsoccer.modules.game.dto.response;

import java.math.BigDecimal;

// balance is the caller's new balance, so the client can update without refetching
public record RegisterResponse(String status, Integer position, BigDecimal balance) {
}
