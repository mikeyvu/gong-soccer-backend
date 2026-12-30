package com.mikey.gongsoccer.modules.ledger.service;

import com.mikey.gongsoccer.modules.ledger.entity.TransactionType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

// Hibernate creates transactions_type_check with the types that exist at the time and never updates it, so a type
// added later would be refused by existing databases. Safe to run on every start: it only acts when one is missing.
@Slf4j
@Component
@Order(TransactionTypeConstraint.ORDER)
@RequiredArgsConstructor
public class TransactionTypeConstraint implements ApplicationRunner {
    // Runs first: TopUpLedgerBackfill adds rows of a type an old constraint refuses
    static final int ORDER = 1;
    private static final String CONSTRAINT = "transactions_type_check";

    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<String> definitions = jdbcTemplate.queryForList("""
                select pg_get_constraintdef(oid) from pg_constraint
                where conrelid = to_regclass('transactions') and conname = ?
                """, String.class, CONSTRAINT);
        List<String> types = Arrays.stream(TransactionType.values()).map(type -> "'" + type.name() + "'").toList();
        if (definitions.isEmpty() || types.stream().allMatch(definitions.getFirst()::contains)) {
            return;
        }
        // Enum names only, so there is nothing to escape
        jdbcTemplate.execute("alter table transactions drop constraint " + CONSTRAINT
                + ", add constraint " + CONSTRAINT + " check (type in ("
                + types.stream().collect(Collectors.joining(", ")) + "))");
        log.info("Updated {} to allow every transaction type", CONSTRAINT);
    }
}
