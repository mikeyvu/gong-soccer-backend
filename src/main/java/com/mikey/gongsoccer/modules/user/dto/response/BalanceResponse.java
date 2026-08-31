package com.mikey.gongsoccer.modules.user.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class BalanceResponse {
    private Long userId;
    private BigDecimal balance;
}
