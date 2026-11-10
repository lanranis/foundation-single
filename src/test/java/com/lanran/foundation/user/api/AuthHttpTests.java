package com.lanran.foundation.user.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lanran.foundation.user.application.AuthFailure;
import com.lanran.foundation.user.application.AuthService;
import com.lanran.foundation.user.application.LoginSessions;
import com.lanran.foundation.user.domain.User;
import com.lanran.foundation.user.infrastructure.wechat.WechatClient;
import com.lanran.foundation.user.infrastructure.wechat.WechatClient.Identity;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Pattern;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.datasource.url=jdbc:postgresql://127.0.0.1:1/test",
            "spring.datasource.username=test",
            "spring.datasource.password=test"
        })
@ActiveProfiles("supabase")
class AuthHttpTests {
    @LocalServerPort int port;
    @MockitoBean AuthService auth;
    @MockitoBean WechatClient wechat;
    @Autowired LoginSessions sessions;
    private final HttpClient client =
            HttpClient.newBuilder()
                    .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                    .build();

    private HttpResponse<String> request(String path, String method, String body, String token)
            throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) builder.header("Content-Type", "application/json");
        builder.method(
                method,
                body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void invalidBodyIsRejectedBeforeAuthentication() throws Exception {
        var response =
                request(
                        "/api/auth/login",
                        "POST",
                        "{\"loginName\":\"a\",\"password\":\"x\"}",
                        null);
        assertEquals(400, response.statusCode());
        verify(auth, never()).login(anyString(), anyString());
    }

    /** 通用异常上提到 support.web 后，业务异常仍需由 AuthErrors 保留原状态码与提示。 */
    @Test
    void authFailureKeepsBusinessStatusAndMessage() throws Exception {
        when(auth.login("bob", "test-password"))
                .thenThrow(new AuthFailure(HttpStatus.CONFLICT, "账号已存在"));
        var response =
                request(
                        "/api/auth/login",
                        "POST",
                        "{\"loginName\":\"bob\",\"password\":\"test-password\"}",
                        null);
        assertEquals(409, response.statusCode());
        assertTrue(response.body().contains("账号已存在"));
    }

    @Test
    void loginProtectedProfileLogoutAndStateReplay() throws Exception {
        Long id = 101L;
        User user = new User(id, "alice", "测试", null, "active", null, null);
        when(auth.login("alice", "test-password")).thenReturn(user);
        when(auth.active(id)).thenReturn(user);
        assertEquals(401, request("/api/auth/me", "GET", null, null).statusCode());
        var login =
                request(
                        "/api/auth/login",
                        "POST",
                        "{\"loginName\":\"alice\",\"password\":\"test-password\"}",
                        null);
        assertEquals(200, login.statusCode());
        assertTrue(login.body().contains("\"loginName\":\"alice\""));
        assertTrue(!Pattern.compile("\"(?:id|userId)\"\\s*:").matcher(login.body()).find());
        var match = Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"").matcher(login.body());
        assertTrue(match.find());
        String token = match.group(1);
        assertEquals(200, request("/api/auth/me", "GET", null, token).statusCode());
        assertEquals(204, request("/api/auth/logout", "POST", null, token).statusCode());
        assertEquals(401, request("/api/auth/me", "GET", null, token).statusCode());

        when(wechat.authorizationUrl(anyString()))
                .thenAnswer(i -> "https://example.com?state=" + i.getArgument(0));
        var identity = new Identity("website", "platform", "app", "openid", "union");
        when(wechat.website("valid-code")).thenReturn(identity);
        when(auth.wechat(identity, null)).thenReturn(user);
        var url = request("/api/auth/wechat/website/authorize", "GET", null, null);
        var stateMatch = Pattern.compile("state=([A-Za-z0-9_-]+)").matcher(url.body());
        assertTrue(stateMatch.find());
        String path =
                "/api/auth/wechat/website/callback?code=valid-code&state=" + stateMatch.group(1);
        assertEquals(200, request(path, "GET", null, null).statusCode());
        assertEquals(401, request(path, "GET", null, null).statusCode());
        verify(wechat, times(1)).website("valid-code");
    }

    @Test
    void changingLoginNameRequiresCurrentSessionAndHidesInternalId() throws Exception {
        Long id = 202L;
        User user = new User(id, null, null, null, "active", null, null);
        User changed = new User(id, "new_name", null, null, "active", null, null);
        when(auth.active(id)).thenReturn(user);
        when(auth.changeLoginName(id, "new_name")).thenReturn(changed);
        String body = "{\"loginName\":\"new_name\"}";
        assertEquals(401, request("/api/auth/me/login-name", "PUT", body, null).statusCode());
        String token = sessions.issue(id).token();
        assertEquals(
                400,
                request("/api/auth/me/login-name", "PUT", "{\"loginName\":\"x\"}", token)
                        .statusCode());
        var response = request("/api/auth/me/login-name", "PUT", body, token);
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"loginName\":\"new_name\""));
        assertTrue(!Pattern.compile("\"(?:id|userId)\"\\s*:").matcher(response.body()).find());
        verify(auth).changeLoginName(id, "new_name");
        assertEquals(id, sessions.resolve(token));
    }
}
