package com.lanran.foundation.user.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.notNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lanran.foundation.user.domain.User;
import com.lanran.foundation.user.infrastructure.UserRepository;
import com.lanran.foundation.user.infrastructure.WechatClient.Identity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

class AuthServiceTests {
    private UserRepository users;
    private AuthService auth;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setup() {
        users = mock(UserRepository.class);
        var tx = mock(TransactionTemplate.class);
        when(tx.execute(any()))
                .thenAnswer(
                        i ->
                                ((TransactionCallback<Object>) i.getArgument(0))
                                        .doInTransaction(null));
        auth =
                new AuthService(
                        users, PasswordEncoderFactories.createDelegatingPasswordEncoder(), tx);
    }

    @Test
    void normalizesAccountsAndRejectsInvalidNames() {
        assertEquals("alice_1", AuthService.normalize(" Alice_1 "));
        assertThrows(AuthFailure.class, () -> AuthService.normalize("名字"));
    }

    @Test
    void fifthWrongPasswordUpdatesLockBeforeReturningFailure() {
        var id = UUID.randomUUID();
        var encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        when(users.password("alice"))
                .thenReturn(
                        new UserRepository.Password(
                                id, encoder.encode("correct-password"), 4, null));
        assertThrows(AuthFailure.class, () -> auth.login("Alice", "wrong-password"));
        verify(users).failed(eq(id), eq(5), notNull());
        verify(users, never()).success(any());
    }

    @Test
    void knownUnionIdLinksNewWebsiteIdentityToExistingUser() {
        var id = UUID.randomUUID();
        User user = new User(id, null, null, "active", "platform", "union");
        when(users.enabled(anyString(), anyString())).thenReturn(true);
        when(users.union("platform", "union")).thenReturn(user);
        when(users.user(id)).thenReturn(user);
        auth.wechat(new Identity("website", "platform", "web-app", "web-openid", "union"), null);
        verify(users).wechat(id, "website", "web-app", "web-openid");
        verify(users, never()).create(any());
    }

    @Test
    void refusesToMergeConflictingIdentities() {
        var id = UUID.randomUUID();
        var other = UUID.randomUUID();
        when(users.enabled(anyString(), anyString())).thenReturn(true);
        when(users.wechat("app", "open")).thenReturn(new UserRepository.Wechat(id, "website"));
        when(users.union("platform", "union"))
                .thenReturn(new User(other, null, null, "active", "platform", "union"));
        assertThrows(
                AuthFailure.class,
                () ->
                        auth.wechat(
                                new Identity("website", "platform", "app", "open", "union"), null));
        verify(users, never()).union(any(), any(), any());
    }

    @Test
    void disabledDictionaryBlocksWechatLogin() {
        assertThrows(
                AuthFailure.class,
                () ->
                        auth.wechat(
                                new Identity("mini_program", "platform", "app", "open", null),
                                null));
        verify(users, never()).create(any());
    }
}
