package com.mikey.gongsoccer.modules.ledger.dto;

import java.math.BigDecimal;

// playersCredit is what the team still owes its players: their balances plus fees on hold.
// teamCredit is the rest of the fund, below zero when the fund no longer covers the players' credit.
public record FinanceSummaryResponse(Long teamId, BigDecimal fundBalance, BigDecimal playersCredit,
                                     BigDecimal teamCredit, BigDecimal totalTopUps, BigDecimal topUpsThisMonth,
                                     BigDecimal totalSpent, BigDecimal spentThisMonth) {
}
