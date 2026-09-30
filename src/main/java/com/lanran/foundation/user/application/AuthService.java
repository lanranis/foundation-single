package com.lanran.foundation.user.application;

import com.lanran.foundation.user.domain.User;
import com.lanran.foundation.user.infrastructure.persistence.repository.UserRepository;
import com.lanran.foundation.user.infrastructure.wechat.WechatClient.Identity;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/** 用户认证与身份绑定业务，使用事务维护身份唯一性与登录锁定信息。 */
@Service
@Profile("supabase")
public class AuthService {

    /** 用户与身份持久化。 */
    private final UserRepository users;

    /** 带算法标识的密码哈希编码器。 */
    private final PasswordEncoder encoder;

    /** 控制账号创建、微信关联及失败计数的事务。 */
    private final TransactionTemplate tx;

    /** 未知账号也执行一次密码校验，减少响应耗时差异。 */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder encoder, TransactionTemplate tx) {
        this.users = users;
        this.encoder = encoder;
        this.tx = tx;
        dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    /** 注册账号密码身份；规范化账号通过数据库唯一约束防止并发重复。 */
    public User register(String name, String password) {
        String normalized = normalize(name);
        password(password);
        String hash = encoder.encode(password);
        return tx.execute(
                s -> {
                    users.lock("password:" + normalized);
                    if (users.loginNameOwner(normalized) != null) {
                        throw failure(HttpStatus.CONFLICT, "账号已存在");
                    }
                    requireDictionary("user_status", "active");
                    Long id = users.create(name.strip());
                    users.loginName(id, name.strip(), normalized);
                    users.password(id, hash);
                    return users.user(id);
                });
    }

    private record Attempt(User user, String error) {}

    /** 当前用户设置或修改登录名；微信用户无需先创建密码身份。 */
    public User changeLoginName(Long userId, String name) {
        String normalized = normalize(name);
        return tx.execute(
                s -> {
                    active(userId);
                    users.lock("password:" + normalized);
                    Long owner = users.loginNameOwner(normalized);
                    if (owner != null && !owner.equals(userId)) {
                        throw failure(HttpStatus.CONFLICT, "账号已存在");
                    }
                    users.loginName(userId, name.strip(), normalized);
                    return users.user(userId);
                });
    }

    /** 验证密码；连续五次错误锁定十五分钟，错误计数在返回失败前提交。 */
    public User login(String name, String password) {
        String normalized = normalize(name);
        password(password);
        Attempt attempt =
                tx.execute(
                        s -> {
                            var p = users.password(normalized);
                            if (p == null) {
                                encoder.matches(password, dummyHash);
                                return new Attempt(null, "账号或密码错误");
                            }
                            Instant now = Instant.now();
                            if (p.lockedUntil() != null && p.lockedUntil().isAfter(now)) {
                                return new Attempt(null, "账号或密码错误，或账号暂时锁定");
                            }
                            if (!encoder.matches(password, p.hash())) {
                                int count =
                                        p.lockedUntil() != null ? 1 : Math.min(p.failures() + 1, 5);
                                users.failed(
                                        p.userId(),
                                        count,
                                        count >= 5 ? now.plus(Duration.ofMinutes(15)) : null);
                                return new Attempt(null, "账号或密码错误");
                            }
                            User user = active(p.userId());
                            users.failed(p.userId(), 0, null);
                            users.success(p.userId());
                            return new Attempt(user, null);
                        });
        // 在事务提交后抛错，保证失败次数和锁定信息持久化。
        if (attempt.error() != null) {
            throw failure(HttpStatus.UNAUTHORIZED, attempt.error());
        }
        return attempt.user();
    }

    /** 检查用户状态及其字典启用状态，用于登录和已有会话鉴权。 */
    public User active(Long id) {
        User user = users.user(id);
        if (user == null
                || !"active".equals(user.status())
                || !users.enabled("user_status", user.status())) {
            throw failure(HttpStatus.FORBIDDEN, "用户不可用");
        }
        return user;
    }

    /** 关联已经由微信服务端验证的身份；bindingUser 非空时执行显式绑定。 */
    public User wechat(Identity identity, Long bindingUser) {
        return tx.execute(
                s -> {
                    users.lock("wechat:" + identity.platform());
                    requireDictionary("wechat_channel", identity.channel());
                    var existing = users.wechat(identity.appId(), identity.openid());
                    if (existing != null && !existing.channel().equals(identity.channel())) {
                        throw failure(HttpStatus.CONFLICT, "微信应用渠道不一致");
                    }
                    User byUnion =
                            identity.unionid() == null
                                    ? null
                                    : users.union(identity.platform(), identity.unionid());
                    Long id =
                            existing == null
                                    ? (byUnion == null ? null : byUnion.id())
                                    : existing.userId();
                    if (existing != null
                            && byUnion != null
                            && !existing.userId().equals(byUnion.id())) {
                        throw failure(HttpStatus.CONFLICT, "微信身份已关联其他用户，请人工确认绑定");
                    }
                    if (bindingUser != null) {
                        if (id != null && !id.equals(bindingUser)) {
                            throw failure(HttpStatus.CONFLICT, "微信已绑定其他用户");
                        }
                        id = bindingUser;
                    }
                    if (id == null) {
                        requireDictionary("user_status", "active");
                        id = users.create(null);
                    }
                    User user = active(id);
                    if (user.wechatPlatformKey() != null
                            && !user.wechatPlatformKey().equals(identity.platform())) {
                        throw failure(HttpStatus.CONFLICT, "用户已绑定其他开放平台账号");
                    }
                    if (user.wechatUnionid() != null
                            && identity.unionid() != null
                            && !user.wechatUnionid().equals(identity.unionid())) {
                        throw failure(HttpStatus.CONFLICT, "用户已绑定其他微信账号");
                    }
                    if (identity.unionid() != null && user.wechatUnionid() == null) {
                        users.union(id, identity.platform(), identity.unionid());
                    }
                    if (existing == null) {
                        users.wechat(id, identity.channel(), identity.appId(), identity.openid());
                    }
                    users.wechatSuccess(identity.appId(), identity.openid());
                    users.success(id);
                    return users.user(id);
                });
    }

    /** 校验并规范化登录账号，以 Locale.ROOT 转换大小写。 */
    public static String normalize(String name) {
        if (name == null || !name.strip().matches("[A-Za-z0-9_]{3,64}")) {
            throw failure(HttpStatus.BAD_REQUEST, "账号需为 3～64 位英文、数字或下划线");
        }
        return name.strip().toLowerCase(Locale.ROOT);
    }

    private static void password(String password) {
        if (password == null
                || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw failure(HttpStatus.BAD_REQUEST, "密码至少 8 个字符，UTF-8 长度不超过 72 字节");
        }
    }

    private void requireDictionary(String type, String code) {
        if (!users.enabled(type, code)) {
            throw failure(HttpStatus.FORBIDDEN, "对应字典项未启用");
        }
    }

    private static AuthFailure failure(HttpStatus status, String message) {
        return new AuthFailure(status, message);
    }
}
