package com.lanran.foundation.user.infrastructure;

import com.lanran.foundation.user.infrastructure.persistence.repository.UserRepository;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lanran.foundation.user.application.AuthFailure;
import com.lanran.foundation.user.application.AuthService;
import com.lanran.foundation.user.infrastructure.wechat.WechatClient.Identity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@SpringBootTest
@ActiveProfiles("supabase")
@EnabledIfSystemProperty(named = "supabase.integration", matches = "true")
@Transactional
class UserDatabaseTests {
    @Autowired AuthService auth;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired javax.sql.DataSource dataSource;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;

    @Test
    void passwordRegistrationLoginAndFailureCounter() {
        String name = "test_" + UUID.randomUUID().toString().replace("-", "");
        var user = auth.register(name, "test-password");
        assertEquals(
                user.id(),
                auth.login(name.toUpperCase(java.util.Locale.ROOT), "test-password").id());
        assertTrue(
                jdbc.queryForObject(
                                "select password_hash from public.tusr_password_identity where"
                                        + " user_id=?",
                                String.class,
                                user.id())
                        .startsWith("{bcrypt}"));
        assertThrows(AuthFailure.class, () -> auth.login(name, "wrong-password"));
        assertEquals(
                1,
                jdbc.queryForObject(
                        "select failed_attempts from public.tusr_password_identity where user_id=?",
                        Integer.class,
                        user.id()));
    }

    @Test
    void loginNameChangeKeepsIdAndPasswordAndEnforcesGlobalUniqueness() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String oldName = "old_" + suffix;
        String newName = "new_" + suffix;
        var user = auth.register(oldName, "test-password");
        assertTrue(user.id() > 0);
        var changed = auth.changeLoginName(user.id(), newName);
        assertEquals(user.id(), changed.id());
        assertEquals(newName, changed.loginName());
        assertEquals(
                user.id(),
                auth.login(newName.toUpperCase(java.util.Locale.ROOT), "test-password").id());
        assertThrows(AuthFailure.class, () -> auth.login(oldName, "test-password"));
        assertThrows(
                AuthFailure.class,
                () -> auth.register(newName.toUpperCase(java.util.Locale.ROOT), "test-password"));
    }

    @Test
    void wechatOnlyUserCanReserveLoginNameWithoutPassword() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        var user =
                auth.wechat(
                        new Identity(
                                "mini_program", "test-platform", "app_" + suffix, "open", null),
                        null);
        assertNull(user.loginName());
        String name = "wx_" + suffix;
        assertEquals(user.id(), auth.changeLoginName(user.id(), name).id());
        assertEquals(
                0,
                jdbc.queryForObject(
                        "select count(*) from public.tusr_password_identity where user_id=?",
                        Integer.class,
                        user.id()));
        assertThrows(AuthFailure.class, () -> auth.register(name, "test-password"));
        var other = auth.register("other_" + suffix, "test-password");
        assertThrows(
                AuthFailure.class,
                () -> auth.changeLoginName(other.id(), name.toUpperCase(java.util.Locale.ROOT)));
    }

    @Test
    void wechatAcrossApplicationsSharesOneUser() {
        String suffix = UUID.randomUUID().toString();
        var mini =
                new Identity(
                        "mini_program",
                        "test-platform",
                        "mini-" + suffix,
                        "open-mini",
                        "union-" + suffix);
        var web =
                new Identity(
                        "website", "test-platform", "web-" + suffix, "open-web", "union-" + suffix);
        var user = auth.wechat(mini, null);
        assertEquals(user.id(), auth.wechat(web, null).id());
        assertEquals(
                2,
                jdbc.queryForObject(
                        "select count(*) from public.tusr_wechat_identity where user_id=?",
                        Integer.class,
                        user.id()));
    }
    @Test
    void mapperPreservesDefaultsNullableTimestampAndAtomicVersionUpdates() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        Long id = users.create(null);
        assertTrue(id > 0);
        assertEquals("active", users.user(id).status());
        assertNull(users.user(id).nickname());
        assertNull(users.user(Long.MAX_VALUE));
        users.loginName(id, "mapper_" + suffix, "mapper_" + suffix);
        users.password(id, "{noop}test-password");
        java.time.Instant until = java.time.Instant.parse("2026-10-01T00:00:00Z");
        users.failed(id, 3, until);
        var password = users.password("mapper_" + suffix);
        assertEquals(3, password.failures());
        assertEquals(until, password.lockedUntil());
        users.failed(id, 0, null);
        assertNull(users.password("mapper_" + suffix).lockedUntil());
        users.success(id);
        assertEquals(2, jdbc.queryForObject(
                "select version from public.tusr_user where id=?", Integer.class, id));
        assertEquals("mapper_" + suffix, users.user(id).loginName());
    }

    @Test
    void returningInsertParticipatesInSpringRollback() {
        Long[] id = new Long[1];
        var tx = new org.springframework.transaction.support.TransactionTemplate(
                transactionManager);
        tx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.executeWithoutResult(status -> {
            id[0] = users.create(null);
            assertEquals("active", users.user(id[0]).status());
            status.setRollbackOnly();
        });
        assertNull(users.user(id[0]));
    }
    @Test
    void advisoryLockBlocksAnotherTransaction() throws Exception {
        String key = "mapper-lock-" + UUID.randomUUID();
        users.lock(key);
        users.lock(key);
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (var settings = connection.createStatement()) {
                    settings.execute("set local lock_timeout = '200ms'");
                }
                try (var statement = connection.prepareStatement(
                        "select pg_advisory_xact_lock(hashtext(?))")) {
                    statement.setString(1, key);
                    var failure = assertThrows(java.sql.SQLException.class, statement::execute);
                    assertEquals("55P03", failure.getSQLState());
                }
            } finally {
                connection.rollback();
            }
        }
    }
}
