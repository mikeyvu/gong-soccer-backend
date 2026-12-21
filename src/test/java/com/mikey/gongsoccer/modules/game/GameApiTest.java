package com.mikey.gongsoccer.modules.game;

import com.mikey.gongsoccer.modules.game.entity.GameEntity;
import com.mikey.gongsoccer.modules.game.entity.GameRegistrationEntity;
import com.mikey.gongsoccer.modules.game.entity.GameStatus;
import com.mikey.gongsoccer.modules.game.entity.RegistrationStatus;
import com.mikey.gongsoccer.modules.ledger.entity.TransactionEntity;
import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import com.mikey.gongsoccer.modules.user.repository.UserRepository;
import com.mikey.gongsoccer.support.CaptainApiTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

// Games, players with a balance, and the checks on balances and ledger rows
public abstract class GameApiTest extends CaptainApiTest {
    @Autowired
    protected UserRepository userRepository;

    protected UserEntity player(String name, String balance) {
        UserEntity user = createMember("ROLE_PLAYER", name);
        user.setBalance(new BigDecimal(balance));
        return user;
    }

    protected GameEntity upcomingGame(int maxPlayers, String fee) {
        return game(team, maxPlayers, fee, Instant.now().plus(Duration.ofDays(1)));
    }

    protected GameEntity game(TeamEntity owner, int maxPlayers, String fee, Instant startsAt) {
        GameEntity game = new GameEntity();
        game.setTeamEntity(owner);
        game.setStatus(GameStatus.SCHEDULED);
        game.setLocation("Beaton Park");
        game.setMaxPlayers(maxPlayers);
        game.setFee(new BigDecimal(fee));
        game.setStartsAt(startsAt);
        entityManager.persist(game);
        return game;
    }

    protected void kickOff(GameEntity game) {
        entityManager.flush();
        entityManager.createQuery("update GameEntity g set g.startsAt = :past where g.id = :id")
                .setParameter("past", Instant.now().minus(Duration.ofHours(2)))
                .setParameter("id", game.getId()).executeUpdate();
        entityManager.clear();
    }

    // A wait-listed row from before the wait list took fees: nothing paid
    protected void waitlistWithoutFee(GameEntity game, UserEntity user, long queueKey) {
        GameRegistrationEntity registration = new GameRegistrationEntity();
        registration.setGame(game);
        registration.setUser(user);
        registration.setStatus(RegistrationStatus.WAITLISTED);
        registration.setJoinedAt(Instant.now());
        registration.setQueueKey(queueKey);
        entityManager.persist(registration);
    }

    protected ResultActions register(GameEntity game, UserEntity user) throws Exception {
        return perform(post("/api/games/{id}/register", game.getId()).with(asPlayer(user)));
    }

    protected ResultActions withdraw(GameEntity game, UserEntity user) throws Exception {
        return perform(post("/api/games/{id}/withdraw", game.getId()).with(asPlayer(user)));
    }

    protected ResultActions confirm(GameEntity game, UserEntity... played) throws Exception {
        return confirmBody(game, Arrays.stream(played).map(user -> user.getId().toString())
                .collect(Collectors.joining(",", "{\"playedUserIds\":[", "]}")));
    }

    protected ResultActions confirmBody(GameEntity game, String body) throws Exception {
        return perform(post("/api/captain/games/{id}/confirm", game.getId()).with(asCaptain())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // Each request starts with an empty persistence context, as a real one does
    protected ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        entityManager.flush();
        entityManager.clear();
        ResultActions result = mockMvc.perform(request);
        entityManager.flush();
        entityManager.clear();
        return result;
    }

    protected void assertBalance(UserEntity user, String expected) {
        assertThat(userRepository.findBalance(user.getId())).isEqualByComparingTo(expected);
    }

    // The player's ledger rows for this game, oldest first, e.g. "GAME_FEE 10.00"
    protected void assertLedger(GameEntity game, UserEntity user, String... expected) {
        List<String> rows = entityManager.createQuery("""
                        select t from TransactionEntity t
                        where t.gameEntity.id = :gameId and t.userEntity.id = :userId order by t.id
                        """, TransactionEntity.class)
                .setParameter("gameId", game.getId()).setParameter("userId", user.getId())
                .getResultList().stream().map(t -> t.getType() + " " + t.getAmount()).toList();
        assertThat(rows).containsExactly(expected);
    }
}
