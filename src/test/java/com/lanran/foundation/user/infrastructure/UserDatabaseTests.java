package com.lanran.foundation.user.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lanran.foundation.user.application.AuthFailure;
import com.lanran.foundation.user.application.AuthService;
import com.lanran.foundation.user.infrastructure.WechatClient.Identity;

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
}
