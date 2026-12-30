package com.mikey.gongsoccer.modules.ledger.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// Top-ups approved before the ledger recorded them would be missing from the Transactions screen, so this adds their
// rows. Balances and the team fund already include them and are not touched. Safe to run on every start: it only adds
// what is missing.
@Slf4j
@Component
@Order(TransactionTypeConstraint.ORDER + 1)
@RequiredArgsConstructor
public class TopUpLedgerBackfill implements ApplicationRunner {
    private final JdbcTemplate jdbcTemplate;

    // The money went into the fund of the team whose captain approved it
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int added = jdbcTemplate.update("""
                insert into transactions (team_id, user_id, top_up_request_id, recorded_by, type, amount, occurred_at)
                select (select m.team_id from team_memberships m join roles r on r.id = m.role_id
                        where m.user_id = t.reviewed_by and r.name = 'ROLE_CAPTAIN' order by m.id limit 1),
                       t.user_id, t.id, t.reviewed_by, 'TOP_UP', t.amount, t.reviewed_at
                from top_up_requests t
                where t.status = 'APPROVED' and t.reviewed_at is not null
                  and exists (select 1 from team_memberships m join roles r on r.id = m.role_id
                              where m.user_id = t.reviewed_by and r.name = 'ROLE_CAPTAIN')
                  and not exists (select 1 from transactions x where x.top_up_request_id = t.id)
                order by t.reviewed_at, t.id
                on conflict (top_up_request_id) do nothing
                """);
        if (added > 0) {
            log.info("Added {} earlier top-ups to the ledger", added);
        }
    }
}
