package com.mikey.gongsoccer.support;

import com.mikey.gongsoccer.modules.team.entity.TeamEntity;
import com.mikey.gongsoccer.modules.team.entity.TeamMembershipEntity;
import com.mikey.gongsoccer.modules.user.entity.RoleEntity;
import com.mikey.gongsoccer.modules.user.entity.UserEntity;
import com.mikey.gongsoccer.modules.user.entity.UserProfileEntity;
import com.mikey.gongsoccer.modules.user.repository.RoleRepository;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

// Runs against the database in .env. Every test is rolled back, and the schema is left alone.
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@AutoConfigureMockMvc
@Transactional
public abstract class CaptainApiTest {
    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected EntityManager entityManager;
    @Autowired
    private RoleRepository roleRepository;

    protected TeamEntity team;
    protected UserEntity captain;

    @BeforeEach
    void createTeamWithCaptain() {
        team = createTeam("Test team");
        captain = createMember("ROLE_CAPTAIN", "Casey Captain");
    }

    protected TeamEntity createTeam(String name) {
        TeamEntity newTeam = new TeamEntity();
        newTeam.setName(name);
        newTeam.setFundBalance(BigDecimal.ZERO);
        entityManager.persist(newTeam);
        return newTeam;
    }

    // A null fullName means the user has no profile
    protected UserEntity createMember(String roleName, String fullName) {
        return createMember(team, roleName, fullName);
    }

    protected UserEntity createMember(TeamEntity memberTeam, String roleName, String fullName) {
        UserEntity user = new UserEntity();
        user.setEmail(UUID.randomUUID() + "@test.invalid");
        user.setPasswordHash("unused");
        user.setBalance(BigDecimal.ZERO);
        user.setEnabled(true);
        entityManager.persist(user);

        TeamMembershipEntity membership = new TeamMembershipEntity();
        membership.setUserEntity(user);
        membership.setTeamEntity(memberTeam);
        membership.setRoleEntity(findOrCreateRole(roleName));
        entityManager.persist(membership);

        if (fullName != null) {
            UserProfileEntity profile = new UserProfileEntity();
            profile.setUserEntity(user);
            profile.setFullName(fullName);
            entityManager.persist(profile);
        }
        return user;
    }

    protected RequestPostProcessor asCaptain() {
        return as(captain, "ROLE_CAPTAIN");
    }

    protected RequestPostProcessor asCaptain(UserEntity otherCaptain) {
        return as(otherCaptain, "ROLE_CAPTAIN");
    }

    protected RequestPostProcessor asPlayer(UserEntity player) {
        return as(player, "ROLE_PLAYER");
    }

    private static RequestPostProcessor as(UserEntity user, String roleName) {
        return authentication(new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority(roleName))));
    }

    // Empties the persistence context first, so entities the test created can't hide a query
    protected long countStatements(ThrowingRunnable request) throws Exception {
        entityManager.flush();
        entityManager.clear();
        Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        request.run();
        return statistics.getPrepareStatementCount();
    }

    private RoleEntity findOrCreateRole(String name) {
        return roleRepository.findRoleEntitiesByName(name).orElseGet(() -> {
            RoleEntity role = new RoleEntity();
            role.setName(name);
            return roleRepository.save(role);
        });
    }

    @FunctionalInterface
    protected interface ThrowingRunnable {
        void run() throws Exception;
    }
}
