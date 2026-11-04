package com.lanran.foundation.user.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lanran.foundation.user.domain.User;
import com.lanran.foundation.user.infrastructure.persistence.entity.UserEntity;
import com.lanran.foundation.user.infrastructure.persistence.mapper.UserMapper;
import com.lanran.foundation.user.infrastructure.persistence.mapper.PasswordIdentityMapper;
import com.lanran.foundation.user.infrastructure.persistence.entity.PasswordIdentityEntity;
import com.lanran.foundation.user.infrastructure.persistence.mapper.WechatIdentityMapper;
import com.lanran.foundation.user.infrastructure.persistence.entity.WechatIdentityEntity;
import com.lanran.foundation.user.infrastructure.persistence.mapper.UserDictionaryMapper;
import com.lanran.foundation.user.infrastructure.persistence.mapper.UserLockMapper;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import java.time.Instant;

/** 用户与登录身份的 MyBatis-Plus 存储适配器。 */
@Repository
@Profile("supabase")
public class UserRepository {

    /** 数据库映射入口。 */
    private final UserMapper mapper;

    /** 密码身份的插入、锁定查询及失败计数映射。 */
    private final PasswordIdentityMapper passwords;

    /** 微信应用身份的查询与登录记录映射。 */
    private final WechatIdentityMapper wechats;

    /** 认证依赖的字典有效性查询映射。 */
    private final UserDictionaryMapper dictionaries;

    /** PostgreSQL 事务级协调锁映射。 */
    private final UserLockMapper locks;

    /**
     * 密码身份的内部不可变快照。
     *
     * @param userId 归属的内部用户主键
     * @param hash 带算法前缀的密码哈希
     * @param failures 连续密码失败次数
     * @param lockedUntil 锁定截止时间；未锁定或锁定已清空时为 null，已过期时仍保留原值
     */
    public record Password(Long userId, String hash, int failures, Instant lockedUntil) {}

    /**
     * 微信身份的内部不可变快照。
     *
     * @param userId 归属的内部用户主键
     * @param channel 登录渠道编码，对应 wechat_channel 字典
     */
    public record Wechat(Long userId, String channel) {}

    /**
     * 创建存储适配器。
     *
     * @param mapper 用户资料查询、创建及原子更新映射
     * @param passwords 密码身份映射
     * @param wechats 微信应用身份映射
     * @param dictionaries 字典有效性查询映射
     * @param locks 事务级协调锁映射
     */
    public UserRepository(UserMapper mapper, PasswordIdentityMapper passwords,
            WechatIdentityMapper wechats, UserDictionaryMapper dictionaries, UserLockMapper locks) {
        this.mapper = mapper;
        this.passwords = passwords;
        this.wechats = wechats;
        this.dictionaries = dictionaries;
        this.locks = locks;
    }

    /**
     * 按主键查询用户，未找到返回 null。
     *
     * @param id 内部用户主键
     * @return 用户领域快照，不存在时返回 null
     */
    public User user(Long id) {
        return toDomain(mapper.selectById(id));
    }

    /**
     * 按开放平台及 UnionID 查询用户。
     *
     * @param platform 开放平台账号标识
     * @param unionid 跨应用统一标识
     * @return 命中的用户领域快照，未找到返回 null
     */
    public User union(String platform, String unionid) {
        return toDomain(mapper.selectOne(new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getWechatPlatformKey, platform)
                .eq(UserEntity::getWechatUnionid, unionid)));
    }

    /**
     * 获取事务级协调锁，必须在事务内调用。
     *
     * <p>使用 PostgreSQL 的 {@code pg_advisory_xact_lock}，锁在事务提交或回滚时自动释放，
     * 无需手动解锁；脱离事务调用会立即释放锁，起不到串行化作用。
     *
     * @param key 业务锁键，由调用方按领域拼接，内部取哈希值作为锁标识
     */
    public void lock(String key) {
        locks.lock(key);
    }

    /**
     * 检查启用字典项并兼容旧版字段。
     *
     * @param type 字典类型，例如 user_status
     * @param code 字典编码，例如 active
     * @return 字典项存在且启用时返回 true；字段缺失时保守返回 false
     */
    public boolean enabled(String type, String code) {
        return dictionaries.enabled(type, code);
    }

    /**
     * 创建用户并返回数据库生成的主键。
     *
     * @param nickname 用户昵称；微信自动建号时传 null
     * @return 数据库生成的用户主键
     */
    public Long create(String nickname) {
        return mapper.create(nickname);
    }

    /**
     * 锁定并读取密码身份。
     *
     * <p>底层 SQL 使用 {@code for update} 锁定身份行，因此同样必须在事务内调用，
     * 以保证后续的失败计数更新与并发登录互斥。
     *
     * @param normalized 规范化后的登录名
     * @return 密码身份快照，账号不存在时返回 null
     */
    public Password password(String normalized) {
        PasswordIdentityEntity entity = passwords.password(normalized);
        return entity == null ? null : new Password(entity.getUserId(), entity.getPasswordHash(),
                entity.getFailedAttempts(), entity.getLockedUntil());
    }

    /**
     * 新增密码身份。
     *
     * <p>失败计数、锁定时间和各时间戳均使用数据库默认值，因此不在此赋值。
     *
     * @param userId 归属的内部用户主键
     * @param hash 带算法前缀的密码哈希，调用方负责完成编码
     */
    public void password(Long userId, String hash) {
        PasswordIdentityEntity entity = new PasswordIdentityEntity();
        entity.setUserId(userId);
        entity.setPasswordHash(hash);
        passwords.insert(entity);
    }

    /**
     * 查询登录名归属。
     *
     * @param normalized 规范化后的登录名
     * @return 占用该登录名的用户主键，未被占用时返回 null
     */
    public Long loginNameOwner(String normalized) {
        return mapper.loginNameOwner(normalized);
    }

    /**
     * 更新登录名并推进版本号。
     *
     * @param userId 内部用户主键
     * @param login 保留原始大小写的登录名，用于展示
     * @param normalized 规范化后的登录名，全局唯一约束建在该列上
     */
    public void loginName(Long userId, String login, String normalized) {
        mapper.loginName(userId, login, normalized);
    }

    /**
     * 更新失败次数并允许清空锁定时间。
     *
     * @param userId 内部用户主键
     * @param failures 待写入的连续失败次数，传 0 表示重置
     * @param until 锁定截止时间；传 null 表示解除锁定，而非保留原值
     */
    public void failed(Long userId, int failures, Instant until) {
        passwords.failed(userId, failures, until);
    }

    /**
     * 记录成功登录。
     *
     * @param userId 内部用户主键
     */
    public void success(Long userId) {
        mapper.success(userId);
    }

    /**
     * 查询微信应用身份。
     *
     * @param appId 微信应用标识
     * @param openid 应用内微信用户标识
     * @return 微信身份快照，未绑定时返回 null
     */
    public Wechat wechat(String appId, String openid) {
        WechatIdentityEntity entity = wechats.selectOne(new LambdaQueryWrapper<WechatIdentityEntity>()
                .eq(WechatIdentityEntity::getAppId, appId)
                .eq(WechatIdentityEntity::getOpenid, openid));
        return entity == null ? null : new Wechat(entity.getUserId(), entity.getChannel());
    }

    /**
     * 绑定微信统一身份到用户主体。
     *
     * @param userId 内部用户主键
     * @param platform 开放平台账号标识
     * @param unionid 开放平台内跨应用统一标识
     */
    public void union(Long userId, String platform, String unionid) {
        mapper.bindUnion(userId, platform, unionid);
    }

    /**
     * 新增微信应用身份。
     *
     * @param userId 归属的内部用户主键
     * @param channel 登录渠道编码，对应 wechat_channel 字典
     * @param appId 微信应用标识
     * @param openid 应用内微信用户标识
     */
    public void wechat(Long userId, String channel, String appId, String openid) {
        wechats.insertWechat(userId, channel, appId, openid);
    }

    /**
     * 更新微信身份登录时间。
     *
     * @param appId 微信应用标识
     * @param openid 应用内微信用户标识
     */
    public void wechatSuccess(String appId, String openid) {
        wechats.wechatSuccess(appId, openid);
    }

    /**
     * 把持久化实体转换为领域快照。
     *
     * @param entity 用户实体，允许为 null
     * @return 领域快照；实体为 null 时返回 null，使调用方一次判空即可表达“用户不存在”
     */
    private static User toDomain(UserEntity entity) {
        return entity == null ? null : entity.toDomain();
    }
}
