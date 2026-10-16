package com.mikey.gongsoccer.modules.team.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class TeamFundBalanceResponse {
    private Long teamId;
    private BigDecimal fundBalance;
}
