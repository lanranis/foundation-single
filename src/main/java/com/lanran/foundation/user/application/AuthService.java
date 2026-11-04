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

    /**
     * 注入持久化、密码编码器和事务模板，并预先计算恒定耗时校验用的占位哈希。
     *
     * @param users 用户与身份持久化
     * @param encoder 带算法标识的密码哈希编码器
     * @param tx 控制账号创建、微信关联及失败计数的事务模板
     */
    public AuthService(UserRepository users, PasswordEncoder encoder, TransactionTemplate tx) {
        this.users = users;
        this.encoder = encoder;
        this.tx = tx;
        // 启动时算一次占位哈希，供未知账号登录时执行等量密码运算。
        dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    /**
     * 注册账号密码身份；规范化账号通过数据库唯一约束防止并发重复。
     *
     * @param name 原始登录名，注册前校验格式并去除首尾空白
     * @param password 原始密码，仅在当前调用内使用，不写入日志
     * @return 创建完成的用户领域快照
     * @throws AuthFailure 账号格式或密码强度不合规返回 400，账号已被占用返回 409，用户状态字典未启用返回 403
     */
    public User register(String name, String password) {
        String normalized = normalize(name);
        password(password);
        // 哈希在事务外计算，避免把 CPU 密集的 BCrypt 运算放进持有数据库锁的临界区。
        String hash = encoder.encode(password);
        return tx.execute(
                s -> {
                    // 先取事务级协调锁，让同一账号的并发注册串行化，使下面的归属预检可靠；
                    // 数据库唯一约束仍是最后一道防线，预检只为返回更明确的 409 提示。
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

    /**
     * 登录事务的结果载体。
     *
     * <p>失败信息必须从事务内带出、等事务提交后再抛异常，否则失败计数会随事务回滚一起丢失。
     *
     * @param user 认证成功时的用户快照，失败时为 null
     * @param error 认证失败时的对外提示，成功时为 null
     */
    private record Attempt(User user, String error) {}

    /**
     * 当前用户设置或修改登录名；微信用户无需先创建密码身份。
     *
     * @param userId 由会话解析出的内部用户主键，不接受客户端指定
     * @param name 目标登录名，需为 3～64 位英文、数字或下划线
     * @return 修改后的用户领域快照
     * @throws AuthFailure 用户不可用返回 403，登录名被其他用户占用返回 409
     */
    public User changeLoginName(Long userId, String name) {
        String normalized = normalize(name);
        return tx.execute(
                s -> {
                    active(userId);
                    users.lock("password:" + normalized);
                    Long owner = users.loginNameOwner(normalized);
                    // 归属者就是本人时放行，允许仅大小写或首尾空白变化的自我改名。
                    if (owner != null && !owner.equals(userId)) {
                        throw failure(HttpStatus.CONFLICT, "账号已存在");
                    }
                    users.loginName(userId, name.strip(), normalized);
                    return users.user(userId);
                });
    }

    /**
     * 验证密码；连续五次错误锁定十五分钟，错误计数在返回失败前提交。
     *
     * @param name 登录账号，不区分大小写
     * @param password 待校验的原始密码
     * @return 认证通过的用户领域快照
     * @throws AuthFailure 账号或密码错误、账号处于锁定期返回 401，用户状态不可用返回 403
     */
    public User login(String name, String password) {
        String normalized = normalize(name);
        password(password);
        Attempt attempt =
                tx.execute(
                        s -> {
                            var p = users.password(normalized);
                            if (p == null) {
                                // 账号不存在也执行一次等量哈希运算，缩小与账号存在时的响应
                                // 耗时差异，降低通过时延枚举有效账号的可行性。
                                encoder.matches(password, dummyHash);
                                return new Attempt(null, "账号或密码错误");
                            }
                            Instant now = Instant.now();
                            if (p.lockedUntil() != null && p.lockedUntil().isAfter(now)) {
                                return new Attempt(null, "账号或密码错误，或账号暂时锁定");
                            }
                            if (!encoder.matches(password, p.hash())) {
                                // 执行到这里说明 lockedUntil 要么为空、要么已过期。
                                // 已过期表示上一轮锁定期结束，计数从 1 重新开始而不是在旧值上累加，
                                // 否则用户会被永久锁死；未锁定过则正常累加，并以 5 封顶防止无界增长。
                                int count =
                                        p.lockedUntil() != null ? 1 : Math.min(p.failures() + 1, 5);
                                // 达到上限写入十五分钟后的锁定截止时间，未达上限则清空既有锁定。
                                users.failed(
                                        p.userId(),
                                        count,
                                        count >= 5 ? now.plus(Duration.ofMinutes(15)) : null);
                                return new Attempt(null, "账号或密码错误");
                            }
                            User user = active(p.userId());
                            // 认证成功清零失败计数并解除锁定，再记录最近登录时间。
                            users.failed(p.userId(), 0, null);
                            users.success(p.userId());
                            return new Attempt(user, null);
                        });
        // 必须在事务提交后才抛错：若在事务内抛出，RuntimeException 会触发回滚，
        // 失败次数和锁定截止时间将永远写不进数据库，锁定机制形同虚设。
        if (attempt.error() != null) {
            throw failure(HttpStatus.UNAUTHORIZED, attempt.error());
        }
        return attempt.user();
    }

    /**
     * 检查用户状态及其字典启用状态，用于登录和已有会话鉴权。
     *
     * @param id 内部用户主键
     * @return 状态可用的用户领域快照
     * @throws AuthFailure 用户不存在、状态非 active 或状态字典项被停用时返回 403
     */
    public User active(Long id) {
        User user = users.user(id);
        // 除了用户自身状态，还要确认字典项仍处于启用状态：
        // 管理员停用字典项即可让存量用户立即失效，无需逐条修改用户记录。
        if (user == null
                || !"active".equals(user.status())
                || !users.enabled("user_status", user.status())) {
            throw failure(HttpStatus.FORBIDDEN, "用户不可用");
        }
        return user;
    }

    /**
     * 关联已经由微信服务端验证的身份；bindingUser 非空时执行显式绑定。
     *
     * @param identity 微信服务端返回并校验通过的身份，openid 必定非空，unionid 可能为 null
     * @param bindingUser 发起显式绑定的当前登录用户主键；为 null 表示普通登录，允许自动创建用户
     * @return 登录或绑定成功的用户领域快照
     * @throws AuthFailure 渠道或用户状态字典未启用返回 403，各类身份归属冲突返回 409
     */
    public User wechat(Identity identity, Long bindingUser) {
        return tx.execute(
                s -> {
                    // 按开放平台加锁，使同一开放平台下的 UnionID 归属判定串行化，
                    // 避免两个并发请求各自建号后再也无法合并。
                    users.lock("wechat:" + identity.platform());
                    requireDictionary("wechat_channel", identity.channel());
                    // 两条相互独立的身份线索：AppID+OpenID 定位具体应用内身份，
                    // 开放平台+UnionID 定位跨应用的同一个人。
                    var existing = users.wechat(identity.appId(), identity.openid());
                    if (existing != null && !existing.channel().equals(identity.channel())) {
                        throw failure(HttpStatus.CONFLICT, "微信应用渠道不一致");
                    }
                    User byUnion =
                            identity.unionid() == null
                                    ? null
                                    : users.union(identity.platform(), identity.unionid());
                    // 归属优先级：已有应用身份 > UnionID 命中的既有用户 > 无归属（后续按需建号）。
                    Long id =
                            existing == null
                                    ? (byUnion == null ? null : byUnion.id())
                                    : existing.userId();
                    // 同一 OpenID 与同一 UnionID 分别指向不同用户，说明历史上存在两个账号；
                    // 自动合并有误伤风险，不提供合并接口，直接拒绝并转人工确认。
                    if (existing != null
                            && byUnion != null
                            && !existing.userId().equals(byUnion.id())) {
                        throw failure(HttpStatus.CONFLICT, "微信身份已关联其他用户，请人工确认绑定");
                    }
                    if (bindingUser != null) {
                        // 显式绑定要求目标微信身份尚未归属他人；归属本人则视为幂等重绑。
                        if (id != null && !id.equals(bindingUser)) {
                            throw failure(HttpStatus.CONFLICT, "微信已绑定其他用户");
                        }
                        id = bindingUser;
                    }
                    if (id == null) {
                        // 仅普通登录允许自动建号；此时登录名为 null，用户可事后自行设置。
                        requireDictionary("user_status", "active");
                        id = users.create(null);
                    }
                    User user = active(id);
                    // 一个用户只归属一个开放平台，跨开放平台的微信身份不得合并到同一账号。
                    if (user.wechatPlatformKey() != null
                            && !user.wechatPlatformKey().equals(identity.platform())) {
                        throw failure(HttpStatus.CONFLICT, "用户已绑定其他开放平台账号");
                    }
                    if (user.wechatUnionid() != null
                            && identity.unionid() != null
                            && !user.wechatUnionid().equals(identity.unionid())) {
                        throw failure(HttpStatus.CONFLICT, "用户已绑定其他微信账号");
                    }
                    // 用户主体缺少 UnionID 而本次身份带有 UnionID 时回填，
                    // 使后续同开放平台下其他应用的登录能通过 UnionID 关联到同一用户。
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

    /**
     * 校验并规范化登录账号，以 Locale.ROOT 转换大小写。
     *
     * @param name 原始登录名，允许为 null
     * @return 去除首尾空白并转为小写的规范化账号，用于唯一性比较
     * @throws AuthFailure 为空或不满足 3～64 位英文、数字或下划线时返回 400
     */
    public static String normalize(String name) {
        if (name == null || !name.strip().matches("[A-Za-z0-9_]{3,64}")) {
            throw failure(HttpStatus.BAD_REQUEST, "账号需为 3～64 位英文、数字或下划线");
        }
        // 固定使用 Locale.ROOT 而非默认区域，避免土耳其语等环境下 I/i 转换
        // 产生与预期不一致的规范化结果，导致同一账号在不同服务器上不唯一。
        return name.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * 校验密码强度与字节长度上限。
     *
     * @param password 原始密码，允许为 null
     * @throws AuthFailure 少于 8 个字符或 UTF-8 超过 72 字节时返回 400
     */
    private static void password(String password) {
        // BCrypt 只取前 72 字节参与运算，超出部分被静默截断；
        // 这里显式拒绝，避免用户误以为设置了更长的密码而实际强度不足。
        if (password == null
                || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw failure(HttpStatus.BAD_REQUEST, "密码至少 8 个字符，UTF-8 长度不超过 72 字节");
        }
    }

    /**
     * 校验字典项处于启用状态。
     *
     * @param type 字典类型，例如 user_status
     * @param code 字典编码，例如 active
     * @throws AuthFailure 字典项缺失或被管理员停用时返回 403
     */
    private void requireDictionary(String type, String code) {
        if (!users.enabled(type, code)) {
            throw failure(HttpStatus.FORBIDDEN, "对应字典项未启用");
        }
    }

    /**
     * 构造带 HTTP 状态码的认证业务异常。
     *
     * @param status 对外返回的状态码
     * @param message 可安全展示给客户端的提示，不含密码或数据库细节
     * @return 认证失败异常
     */
    private static AuthFailure failure(HttpStatus status, String message) {
        return new AuthFailure(status, message);
    }
}
