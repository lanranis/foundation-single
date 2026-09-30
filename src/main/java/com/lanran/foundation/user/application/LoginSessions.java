package com.lanran.foundation.user.application;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;

/** 单机初版内存会话。重启后失效；多实例或持久会话需替换此实现。 */
@Component
public class LoginSessions {

    public record Session(Long userId, Instant expiresAt) {}

    public record Issued(String token, Instant expiresAt) {}

    private final ConcurrentHashMap<String, Session> sessions = new ConcurrentHashMap<>();

    private final SecureRandom random = new SecureRandom();

    private final Clock clock;

    public LoginSessions() {
        this(Clock.systemUTC());
    }

    LoginSessions(Clock clock) {
        this.clock = clock;
    }

    /** 签发两小时有效的随机凭证，并清理过期会话。 */
    public synchronized Issued issue(Long userId) {
        Instant now = clock.instant();
        sessions.entrySet().removeIf(e -> !e.getValue().expiresAt().isAfter(now));
        if (sessions.size() >= 10000) {
            throw new AuthFailure(HttpStatus.SERVICE_UNAVAILABLE, "会话容量已满");
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expires = now.plus(Duration.ofHours(2));
        sessions.put(token, new Session(userId, expires));
        return new Issued(token, expires);
    }

    /** 解析有效凭证对应的用户，未知或过期凭证返回 null。 */
    public Long resolve(String token) {
        if (token == null) {
            return null;
        }
        Session s = sessions.get(token);
        if (s == null) {
            return null;
        }
        if (!s.expiresAt().isAfter(clock.instant())) {
            sessions.remove(token);
            return null;
        }
        return s.userId();
    }

    /** 立即撤销当前凭证，不影响其他设备会话。 */
    public void revoke(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }
}
