package com.lanran.foundation.user.infrastructure;

import com.lanran.foundation.user.domain.User;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** 用户与登录身份的 JDBC 存储适配器；字典同时兼容旧库 is_enabled 字段。 */
@Repository
@Profile("supabase")
public class UserRepository {

    /** JDBC 查询与更新入口。 */
    private final JdbcTemplate jdbc;

    private static final RowMapper<User> USER =
            (r, n) ->
                    new User(
                            r.getObject("id", UUID.class),
                            r.getString("nickname"),
                            r.getString("avatar_url"),
                            r.getString("status"),
                            r.getString("wechat_platform_key"),
                            r.getString("wechat_unionid"));

    public record Password(UUID userId, String hash, int failures, Instant lockedUntil) {}

    public record Wechat(UUID userId, String channel) {}

    public UserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 获取事务级协调锁，调用方必须在事务内使用。 */
    public void lock(String key) {
        jdbc.query("select pg_advisory_xact_lock(hashtext(?))", r -> {}, key);
    }

    /** 检查指定类型下的字典项是否存在并启用，兼容旧版启用字段。 */
    public boolean enabled(String type, String code) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject(
                        """
                        select exists(select 1 from public.tcomm_dict d where dict_type=? and dict_code=?
                        and coalesce((to_jsonb(d)->>'enabled')::boolean,(to_jsonb(d)->>'is_enabled')::boolean,false))
                        """,
                        Boolean.class,
                        type,
                        code));
    }

    /** 按用户主键查询领域快照，未找到返回 null。 */
    public User user(UUID id) {
        return first(jdbc.query("select * from public.tusr_user where id=?", USER, id));
    }

    /** 创建默认正常状态的用户并返回数据库生成的主键。 */
    public UUID create(String nickname) {
        return jdbc.queryForObject(
                "insert into public.tusr_user(nickname) values(?) returning id",
                UUID.class,
                nickname);
    }

    /** 锁定并读取规范化账号对应的密码身份。 */
    public Password password(String normalized) {
        return first(
                jdbc.query(
                        """
                        select user_id,password_hash,failed_attempts,locked_until
                        from public.tusr_password_identity where normalized_login_name=? for update
                        """,
                        (r, n) ->
                                new Password(
                                        r.getObject(1, UUID.class),
                                        r.getString(2),
                                        r.getInt(3),
                                        r.getTimestamp(4) == null
                                                ? null
                                                : r.getTimestamp(4).toInstant()),
                        normalized));
    }

    /** 创建账号密码身份；账号及用户唯一性由数据库约束保证。 */
    public void password(UUID userId, String login, String normalized, String hash) {
        jdbc.update(
                """
                insert into public.tusr_password_identity(user_id,login_name,normalized_login_name,password_hash)
                values(?,?,?,?)
                """,
                userId,
                login,
                normalized,
                hash);
    }

    /** 更新连续失败次数及锁定截止时间，成功时传入 0 和 null。 */
    public void failed(UUID userId, int failures, Instant until) {
        jdbc.update(
                """
                update public.tusr_password_identity set failed_attempts=?,locked_until=?,updated_at=now()
                where user_id=?
                """,
                failures,
                until == null ? null : java.sql.Timestamp.from(until),
                userId);
    }

    /** 记录成功登录时间，并推进用户版本号。 */
    public void success(UUID userId) {
        jdbc.update(
                "update public.tusr_user set last_login_at=now(),updated_at=now(),version=version+1"
                    + " where id=?",
                userId);
    }

    /** 按 AppID/OpenID 查询已绑定的微信应用身份。 */
    public Wechat wechat(String appId, String openid) {
        return first(
                jdbc.query(
                        "select user_id,channel from public.tusr_wechat_identity where app_id=? and"
                            + " openid=?",
                        (r, n) -> new Wechat(r.getObject(1, UUID.class), r.getString(2)),
                        appId,
                        openid));
    }

    /** 按开放平台及 UnionID 查找跨应用的同一用户。 */
    public User union(String platform, String unionid) {
        return first(
                jdbc.query(
                        "select * from public.tusr_user where wechat_platform_key=? and"
                            + " wechat_unionid=?",
                        USER,
                        platform,
                        unionid));
    }

    /** 将已验证的微信统一标识写入用户，由调用方先检查冲突。 */
    public void union(UUID userId, String platform, String unionid) {
        jdbc.update(
                """
                update public.tusr_user set wechat_platform_key=?,wechat_unionid=?,updated_at=now(),version=version+1
                where id=?
                """,
                platform,
                unionid,
                userId);
    }

    /** 新增具体应用的微信身份，渠道必须引用有效字典编码。 */
    public void wechat(UUID userId, String channel, String appId, String openid) {
        jdbc.update(
                """
                insert into public.tusr_wechat_identity(user_id,channel,app_id,openid,last_login_at)
                values(?,?,?,?,now())
                """,
                userId,
                channel,
                appId,
                openid);
    }

    /** 更新具体微信身份的最近登录时间。 */
    public void wechatSuccess(String appId, String openid) {
        jdbc.update(
                "update public.tusr_wechat_identity set last_login_at=now(),updated_at=now() where"
                    + " app_id=? and openid=?",
                appId,
                openid);
    }

    private static <T> T first(List<T> list) {
        return list.isEmpty() ? null : list.getFirst();
    }
}
