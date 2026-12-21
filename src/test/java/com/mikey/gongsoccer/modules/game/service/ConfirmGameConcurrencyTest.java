package com.mikey.gongsoccer.modules.game.service;

import com.mikey.gongsoccer.common.exception.ConflictException;
import com.mikey.gongsoccer.modules.game.GameApiTest;
import com.mikey.gongsoccer.modules.game.dto.request.ConfirmGameRequest;
import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.transaction.TestTransaction;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

// Two confirms can only race over committed rows, so this commits and leaves its rows behind. It is skipped
// in the public schema: point SPRING_DATASOURCE_URL at a throwaway schema (?currentSchema=...) to run it.
class ConfirmGameConcurrencyTest extends GameApiTest {
    @Autowired
    private GameService gameService;

    @BeforeEach
    void onlyInAThrowawaySchema() {
        Object schema = entityManager.createNativeQuery("select cast(current_schema() as text)").getSingleResult();
        assumeFalse("public".equals(schema), "Needs a throwaway schema");
    }

    @RepeatedTest(5)
    void twoConfirmsOfOneGameSettleOnce() throws Exception {
        GameEntity game = upcomingGame(2, "10.00");
        UserEntity noShow = player("No Show", "10.00");
        UserEntity turnedUp = player("Turned Up", "30.00");
        register(game, noShow);
        kickOff(game);
        commit();

        ConfirmGameRequest request = new ConfirmGameRequest(List.of(turnedUp.getId()));
        assertThat(race(game, game, request)).containsExactlyInAnyOrder("OK", GameReasons.ALREADY_CONFIRMED);

        assertBalance(noShow, "5.00");
        assertLedger(game, noShow, "GAME_FEE 10.00", "GAME_REFUND 5.00");
        assertBalance(turnedUp, "20.00");
        assertLedger(game, turnedUp, "GAME_FEE 10.00");
    }

    // The same players in two games settling at once: no deadlock, and the last $10 is only taken once
    @RepeatedTest(5)
    void twoGamesCannotTakeABalanceBelowZero() throws Exception {
        GameEntity first = upcomingGame(2, "10.00");
        GameEntity second = upcomingGame(2, "10.00");
        UserEntity noShow = player("No Show", "20.00");
        UserEntity turnedUp = player("Turned Up", "10.00");
        register(first, noShow);
        register(second, noShow);
        kickOff(first);
        kickOff(second);
        commit();

        ConfirmGameRequest request = new ConfirmGameRequest(List.of(turnedUp.getId()));
        assertThat(race(first, second, request)).containsExactlyInAnyOrder("OK", GameReasons.INSUFFICIENT_BALANCE);

        assertBalance(turnedUp, "0.00");
        assertBalance(noShow, "5.00");
    }

    private void commit() {
        TestTransaction.flagForCommit();
        TestTransaction.end();
    }

    private List<String> race(GameEntity first, GameEntity second, ConfirmGameRequest request) throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<String> a = pool.submit(confirmCall(start, first, request));
            Future<String> b = pool.submit(confirmCall(start, second, request));
            return List.of(a.get(), b.get());
        }
    }

    private Callable<String> confirmCall(CyclicBarrier start, GameEntity game, ConfirmGameRequest request) {
        return () -> {
            start.await();
            try {
                gameService.confirm(captain.getId(), game.getId(), request);
                return "OK";
            } catch (ConflictException conflict) {
                return conflict.getReason();
            }
        };
    }
}
