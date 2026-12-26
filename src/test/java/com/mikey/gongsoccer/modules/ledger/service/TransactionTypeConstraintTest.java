package com.mikey.gongsoccer.modules.ledger.service;

import com.mikey.gongsoccer.support.CaptainApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

// Changing a constraint is transactional in Postgres, so the rollback covers it
class TransactionTypeConstraintTest extends CaptainApiTest {
    @Autowired
    private TransactionTypeConstraint constraint;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void anOldConstraintIsUpdatedAndACurrentOneLeftAlone() {
        jdbcTemplate.execute("alter table transactions drop constraint if exists transactions_type_check");
        jdbcTemplate.execute("alter table transactions add constraint transactions_type_check "
                + "check (type in ('GAME_FEE', 'GAME_REFUND')) not valid");

        constraint.run(null);
        assertThat(definition()).contains("'GAME_FEE'", "'GAME_REFUND'", "'PLAYER_PAYBACK'");

        Long updated = constraintId();
        constraint.run(null);
        assertThat(constraintId()).isEqualTo(updated);
    }

    @Test
    void nothingHappensWithoutAConstraint() {
        jdbcTemplate.execute("alter table transactions drop constraint if exists transactions_type_check");
        constraint.run(null);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from pg_constraint where conrelid = to_regclass('transactions') "
                        + "and conname = 'transactions_type_check'", Integer.class)).isZero();
    }

    private String definition() {
        return jdbcTemplate.queryForObject("select pg_get_constraintdef(oid) from pg_constraint "
                + "where conrelid = to_regclass('transactions') and conname = 'transactions_type_check'", String.class);
    }

    private Long constraintId() {
        return jdbcTemplate.queryForObject("select oid from pg_constraint "
                + "where conrelid = to_regclass('transactions') and conname = 'transactions_type_check'", Long.class);
    }
}
