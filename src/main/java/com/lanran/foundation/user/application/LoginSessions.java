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

    /**
     * 内存中保存的会话条目。
     *
     * @param userId 会话归属的内部用户主键
     * @param expiresAt 失效时刻，严格晚于当前时间才视为有效
     */
    public record Session(Long userId, Instant expiresAt) {}

    /**
     * 签发结果，直接对应登录响应的凭证字段。
     *
     * @param token 随机访问凭证，客户端需以 {@code Authorization: Bearer} 方式回传
     * @param expiresAt 凭证失效时刻
     */
    public record Issued(String token, Instant expiresAt) {}

    /** 凭证到会话的映射；单机初版不共享、不持久化，应用重启后全部失效。 */
    private final ConcurrentHashMap<String, Session> sessions = new ConcurrentHashMap<>();

    /** 凭证随机数源，必须使用密码学安全实现，避免凭证可被预测。 */
    private final SecureRandom random = new SecureRandom();

    /** 时间源，拆出为字段以便测试注入固定时钟。 */
    private final Clock clock;

    /** 创建使用系统 UTC 时钟的会话管理器。 */
    public LoginSessions() {
        this(Clock.systemUTC());
    }

    /**
     * 使用指定时钟创建会话管理器，仅供测试验证过期行为。
     *
     * @param clock 时间源
     */
    LoginSessions(Clock clock) {
        this.clock = clock;
    }

    /**
     * 签发两小时有效的随机凭证，并清理过期会话。
     *
     * @param userId 会话归属的内部用户主键
     * @return 凭证及其失效时刻
     * @throws AuthFailure 有效会话数达到上限时返回 503
     */
    public synchronized Issued issue(Long userId) {
        Instant now = clock.instant();
        // 不引入后台调度线程，而是借签发时机做惰性清理；
        // 单机初版下登录频率足以保证过期条目不会长期堆积。
        sessions.entrySet().removeIf(e -> !e.getValue().expiresAt().isAfter(now));
        // 容量上限防止伪造大量登录请求耗尽内存；清理后仍达上限说明并发会话确实过多。
        if (sessions.size() >= 10000) {
            throw new AuthFailure(HttpStatus.SERVICE_UNAVAILABLE, "会话容量已满");
        }
        // 32 字节即 256 位随机凭证，使用 URL 安全且无填充的 Base64，
        // 便于直接放进 Authorization 头和 URL 而不需额外转义。
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expires = now.plus(Duration.ofHours(2));
        sessions.put(token, new Session(userId, expires));
        return new Issued(token, expires);
    }

    /**
     * 解析有效凭证对应的用户，未知或过期凭证返回 null。
     *
     * @param token 客户端回传的访问凭证，允许为 null
     * @return 凭证有效时返回用户主键，否则返回 null
     */
    public Long resolve(String token) {
        if (token == null) {
            return null;
        }
        Session s = sessions.get(token);
        if (s == null) {
            return null;
        }
        // 读到已过期条目时顺手删除，使长时间未被签发请求触及的会话也能逐步释放。
        if (!s.expiresAt().isAfter(clock.instant())) {
            sessions.remove(token);
            return null;
        }
        return s.userId();
    }

    /**
     * 立即撤销当前凭证，不影响其他设备会话。
     *
     * @param token 待撤销的访问凭证，为 null 时不做任何处理
     */
    public void revoke(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }
}
