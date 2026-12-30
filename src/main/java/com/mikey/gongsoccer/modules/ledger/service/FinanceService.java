package com.mikey.gongsoccer.modules.ledger.service;

import com.mikey.gongsoccer.modules.game.service.GameTime;
import com.mikey.gongsoccer.modules.ledger.dto.FinanceSummaryResponse;
import com.mikey.gongsoccer.modules.ledger.repository.MoneyEntryRepository;
import com.mikey.gongsoccer.modules.team.service.TeamService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;

// The totals on the captain's Finance tab
@Service
@RequiredArgsConstructor
public class FinanceService {
    private final MoneyEntryRepository moneyEntryRepository;
    private final TeamService teamService;

    @Transactional(readOnly = true)
    public FinanceSummaryResponse summary(Long captainId) {
        YearMonth month = YearMonth.from(LocalDate.now(GameTime.TEAM_ZONE));
        return moneyEntryRepository.summary(teamService.getCaptainTeamId(captainId), month);
    }
}
