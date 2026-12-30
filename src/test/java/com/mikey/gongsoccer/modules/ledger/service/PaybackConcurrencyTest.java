package com.mikey.gongsoccer.modules.ledger.service;

import com.mikey.gongsoccer.common.exception.ConflictException;
import com.mikey.gongsoccer.modules.game.GameApiTest;
import com.mikey.gongsoccer.modules.game.dto.request.ConfirmGameRequest;
import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.game.service.GameService;
import com.mikey.gongsoccer.modules.ledger.dto.ExpenseRequest;
import com.mikey.gongsoccer.modules.ledger.dto.ExpenseType;
import com.mikey.gongsoccer.modules.ledger.dto.PaybackRequest;
import com.mikey.gongsoccer.modules.team.repository.TeamRepository;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

// Commits its rows, so like ConfirmGameConcurrencyTest it only runs in a throwaway schema
class PaybackConcurrencyTest extends GameApiTest {
    @Autowired
    private PaybackService paybackService;
    @Autowired
    private ExpenseService expenseService;
    @Autowired
    private GameService gameService;
    @Autowired
    private TeamRepository teamRepository;

    private UserEntity sam;

    @BeforeEach
    void onlyInAThrowawaySchema() {
        Object schema = entityManager.createNativeQuery("select cast(current_schema() as text)").getSingleResult();
        assumeFalse("public".equals(schema), "Needs a throwaway schema");
        team.setFundBalance(new BigDecimal("100.00"));
        sam = player("Sam Patel", "45.00");
    }

    @RepeatedTest(5)
    void twoPaybacksCannotSpendTheSameBalance() throws Exception {
        commit();
        assertThat(race(this::payBackAll, this::payBackAll))
                .containsExactlyInAnyOrder("OK", PaybackService.BALANCE_TOO_LOW);
        assertMoney("0.00", "55.00");
    }

    @RepeatedTest(5)
    void twoDeletesPutTheMoneyBackOnce() throws Exception {
        commit();
        Long id = paybackService.record(captain.getId(), sam.getId(), request("45.00")).id();
        Runnable delete = () -> paybackService.delete(captain.getId(), id);
        assertThat(race(delete, delete)).containsExactlyInAnyOrder("OK", "404");
        assertMoney("45.00", "100.00");
    }

    // The captain plays too, so both need the captain's row as well as Sam's: no deadlock either way round
    @RepeatedTest(5)
    void aPaybackAndAConfirmDoNotDeadlock() throws Exception {
        entityManager.merge(captain).setBalance(new BigDecimal("10.00"));
        GameEntity game = upcomingGame(5, "10.00");
        kickOff(game);
        commit();
        ConfirmGameRequest played = new ConfirmGameRequest(List.of(sam.getId(), captain.getId()));
        assertThat(race(() -> paybackService.record(captain.getId(), sam.getId(), request("20.00")),
                () -> gameService.confirm(captain.getId(), game.getId(), played))).containsExactly("OK", "OK");
        assertMoney("15.00", "80.00");
    }

    @RepeatedTest(5)
    void twoExpensesCannotSpendTheSameFund() throws Exception {
        commit();
        Runnable spend = () -> expenseService.record(captain.getId(), expense("80.00"));
        assertThat(race(spend, spend)).containsExactlyInAnyOrder("OK", PaybackService.FUND_TOO_LOW);
        assertMoney("45.00", "20.00");
    }

    // The captain pays themselves back, so both need the captain's row and the team's: no deadlock
    @RepeatedTest(5)
    void anExpenseAndAPaybackDoNotDeadlock() throws Exception {
        entityManager.merge(captain).setBalance(new BigDecimal("10.00"));
        commit();
        assertThat(race(() -> expenseService.record(captain.getId(), expense("30.00")),
                () -> paybackService.record(captain.getId(), captain.getId(), request("10.00"))))
                .containsExactly("OK", "OK");
        assertMoney("45.00", "60.00");
    }

    private static ExpenseRequest expense(String amount) {
        return new ExpenseRequest(ExpenseType.PITCH_FEE, new BigDecimal(amount), null, null);
    }

    private void payBackAll() {
        paybackService.record(captain.getId(), sam.getId(), request("45.00"));
    }

    private static PaybackRequest request(String amount) {
        return new PaybackRequest(new BigDecimal(amount), null, null);
    }

    private void assertMoney(String balance, String fund) {
        assertBalance(sam, balance);
        assertThat(teamRepository.findFundBalance(team.getId())).isEqualByComparingTo(fund);
    }

    private void commit() {
        TestTransaction.flagForCommit();
        TestTransaction.end();
    }

    private static List<String> race(Runnable first, Runnable second) throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<String> a = pool.submit(() -> outcome(start, first));
            Future<String> b = pool.submit(() -> outcome(start, second));
            return List.of(a.get(), b.get());
        }
    }

    private static String outcome(CyclicBarrier start, Runnable action) throws Exception {
        start.await();
        try {
            action.run();
            return "OK";
        } catch (ConflictException conflict) {
            return conflict.getReason();
        } catch (ResponseStatusException error) {
            return String.valueOf(error.getStatusCode().value());
        }
    }
}
