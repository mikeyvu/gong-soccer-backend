package com.mikey.gongsoccer.modules.ledger.repository;

import com.mikey.gongsoccer.modules.game.service.GameTime;
import com.mikey.gongsoccer.modules.ledger.dto.FinanceSummaryResponse;
import com.mikey.gongsoccer.modules.ledger.dto.MoneyFilter;
import com.mikey.gongsoccer.modules.ledger.dto.MoneyKind;
import com.mikey.gongsoccer.modules.ledger.dto.RefundReason;
import com.mikey.gongsoccer.modules.ledger.dto.TransactionResponse.Person;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Reads the ledger the way the Transactions screen shows it. Plain SQL, because an entry is not always one row:
// a confirmed game and a cancelled game are each one entry for every player in it.
@Repository
@RequiredArgsConstructor
public class MoneyEntryRepository {
    // Cancelling and confirming stamp the game and its refunds with the same time, which is how a refund's reason is
    // told: anything earlier on that game was a withdrawal.
    private static final String ENTRIES = """
            with entries as (
                select 'ledger-' || t.id as id,
                       case t.type when 'GAME_REFUND' then 'REFUND' else t.type end as kind,
                       t.amount, t.occurred_at,
                       coalesce(t.paid_on, cast(t.occurred_at at time zone :zone as date)) as entry_date,
                       t.user_id, t.game_id, t.note,
                       case when t.type = 'PLAYER_PAYBACK' then t.id end as payback_id,
                       case when t.type in ('PITCH_FEE', 'EQUIPMENT') then t.id end as expense_id,
                       case when t.type <> 'GAME_REFUND' then null
                            when g.confirmed_at is null or t.occurred_at < g.confirmed_at then 'WITHDREW'
                            when exists (select 1 from game_registrations r
                                         where r.game_id = t.game_id and r.user_id = t.user_id
                                           and r.attendance = 'NO_SHOW') then 'NO_SHOW'
                            else 'NO_SPOT' end as reason
                from transactions t
                left join games g on g.id = t.game_id
                where t.team_id = :teamId and t.deleted_at is null
                  and t.type in ('TOP_UP', 'PLAYER_PAYBACK', 'PITCH_FEE', 'EQUIPMENT', 'GAME_REFUND')
                  and not (t.type = 'GAME_REFUND' and g.cancelled_at is not null and t.occurred_at >= g.cancelled_at)
                union all
                select 'cancelled-' || g.id, 'REFUND', sum(t.amount), g.cancelled_at,
                       cast(g.cancelled_at at time zone :zone as date),
                       null, g.id, null, null, null, 'GAME_CANCELLED'
                from games g
                join transactions t on t.game_id = g.id and t.type = 'GAME_REFUND' and t.deleted_at is null
                                   and t.occurred_at >= g.cancelled_at
                where g.team_id = :teamId
                group by g.id
                union all
                select 'fees-' || g.id, 'GAME_FEES', sum(r.fee_charged), g.confirmed_at,
                       cast(g.confirmed_at at time zone :zone as date),
                       null, g.id, null, null, null, null
                from games g
                join game_registrations r on r.game_id = g.id and r.status = 'REGISTERED'
                where g.team_id = :teamId and g.confirmed_at is not null
                group by g.id
                having sum(r.fee_charged) > 0
            )
            """;
    private static final String FILTERS = """
             where e.kind in (:kinds) and e.entry_date between :from and :to
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public long count(Long teamId, Collection<MoneyKind> kinds, LocalDate from, LocalDate to) {
        Long count = jdbcTemplate.queryForObject(
                ENTRIES + "select count(*) from entries e" + FILTERS, params(teamId, kinds, from, to), Long.class);
        return count == null ? 0 : count;
    }

    public List<MoneyEntryRow> find(Long teamId, Collection<MoneyKind> kinds, LocalDate from, LocalDate to,
                                    boolean oldestFirst, int size, long offset) {
        String direction = oldestFirst ? " asc" : " desc";
        return jdbcTemplate.query(ENTRIES + """
                        select e.*, g.location, coalesce(p.full_name, u.email) as player_name
                        from entries e
                        left join games g on g.id = e.game_id
                        left join users u on u.id = e.user_id
                        left join user_profile p on p.user_id = e.user_id
                        """ + FILTERS
                        + " order by e.entry_date" + direction + ", e.occurred_at" + direction + ", e.id" + direction
                        + " limit :size offset :offset",
                params(teamId, kinds, from, to).addValue("size", size).addValue("offset", offset),
                (rs, i) -> toRow(rs));
    }

    // One statement, so the totals always belong to the same moment. The members and the fees on hold are the ones
    // the member list shows (TeamMembershipRepository.findTeamPlayers).
    public FinanceSummaryResponse summary(Long teamId, YearMonth month) {
        return jdbcTemplate.queryForObject(ENTRIES + """
                        , members as (
                            select distinct tm.user_id
                            from team_memberships tm
                            join roles r on r.id = tm.role_id
                            where tm.team_id = :teamId and r.name in ('ROLE_PLAYER', 'ROLE_CAPTAIN')
                        )
                        select coalesce(team.fund_balance, 0) as fund,
                               (select coalesce(sum(u.balance), 0) from users u
                                where u.id in (select user_id from members))
                               + (select coalesce(sum(r.fee_charged), 0)
                                  from game_registrations r
                                  join games g on g.id = r.game_id
                                  where g.team_id = :teamId and g.confirmed_at is null and g.status = 'SCHEDULED'
                                    and r.user_id in (select user_id from members)) as credit,
                               money.*
                        from teams team
                        cross join (
                            select coalesce(sum(e.amount) filter (where e.kind in (:in)), 0) as total_in,
                                   coalesce(sum(e.amount) filter (where e.kind in (:in)
                                       and e.entry_date between :from and :to), 0) as month_in,
                                   coalesce(sum(e.amount) filter (where e.kind in (:out)), 0) as total_out,
                                   coalesce(sum(e.amount) filter (where e.kind in (:out)
                                       and e.entry_date between :from and :to), 0) as month_out
                            from entries e
                        ) money
                        where team.id = :teamId
                        """,
                new MapSqlParameterSource("teamId", teamId)
                        .addValue("zone", GameTime.TEAM_ZONE.getId())
                        .addValue("in", names(MoneyFilter.MONEY_IN.getKinds()))
                        .addValue("out", names(MoneyFilter.MONEY_OUT.getKinds()))
                        .addValue("from", month.atDay(1))
                        .addValue("to", month.atEndOfMonth()),
                (rs, i) -> {
                    BigDecimal fund = rs.getBigDecimal("fund");
                    BigDecimal credit = rs.getBigDecimal("credit");
                    return new FinanceSummaryResponse(teamId, fund, credit, fund.subtract(credit),
                            rs.getBigDecimal("total_in"), rs.getBigDecimal("month_in"),
                            rs.getBigDecimal("total_out"), rs.getBigDecimal("month_out"));
                });
    }

    // Who paid for each of these confirmed games, by game id
    public Map<Long, List<Person>> findPayers(Collection<Long> gameIds) {
        return people("""
                select r.game_id, r.user_id, coalesce(p.full_name, u.email) as name, r.fee_charged as amount,
                       coalesce(r.attendance = 'NO_SHOW', false) as no_show
                from game_registrations r
                join users u on u.id = r.user_id
                left join user_profile p on p.user_id = r.user_id
                where r.game_id in (:gameIds) and r.status = 'REGISTERED' and r.fee_charged > 0
                order by lower(coalesce(p.full_name, u.email)), r.user_id
                """, gameIds);
    }

    // Who got money back when each of these games was cancelled, by game id
    public Map<Long, List<Person>> findRefunded(Collection<Long> gameIds) {
        return people("""
                select t.game_id, t.user_id, coalesce(p.full_name, u.email) as name, t.amount, false as no_show
                from transactions t
                join games g on g.id = t.game_id
                join users u on u.id = t.user_id
                left join user_profile p on p.user_id = t.user_id
                where t.game_id in (:gameIds) and t.type = 'GAME_REFUND' and t.deleted_at is null
                  and t.occurred_at >= g.cancelled_at
                order by lower(coalesce(p.full_name, u.email)), t.user_id, t.id
                """, gameIds);
    }

    private Map<Long, List<Person>> people(String sql, Collection<Long> gameIds) {
        Map<Long, List<Person>> byGame = new HashMap<>();
        if (!gameIds.isEmpty()) {
            jdbcTemplate.query(sql, new MapSqlParameterSource("gameIds", gameIds), rs -> {
                byGame.computeIfAbsent(rs.getLong("game_id"), id -> new ArrayList<>()).add(new Person(
                        rs.getLong("user_id"), rs.getString("name"), rs.getBigDecimal("amount"),
                        rs.getBoolean("no_show")));
            });
        }
        return byGame;
    }

    private static MapSqlParameterSource params(Long teamId, Collection<MoneyKind> kinds, LocalDate from, LocalDate to) {
        return new MapSqlParameterSource("teamId", teamId)
                .addValue("zone", GameTime.TEAM_ZONE.getId())
                .addValue("kinds", names(kinds))
                .addValue("from", from)
                .addValue("to", to);
    }

    private static List<String> names(Collection<MoneyKind> kinds) {
        return kinds.stream().map(MoneyKind::name).toList();
    }

    private static MoneyEntryRow toRow(ResultSet rs) throws SQLException {
        String reason = rs.getString("reason");
        return new MoneyEntryRow(rs.getString("id"), MoneyKind.valueOf(rs.getString("kind")),
                rs.getBigDecimal("amount"), rs.getObject("entry_date", LocalDate.class),
                rs.getObject("occurred_at", OffsetDateTime.class).toInstant(), rs.getString("player_name"),
                rs.getObject("game_id", Long.class), rs.getString("location"),
                reason == null ? null : RefundReason.valueOf(reason), rs.getString("note"),
                rs.getObject("payback_id", Long.class), rs.getObject("expense_id", Long.class));
    }
}
