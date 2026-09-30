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

    private final PasswordIdentityMapper passwords;

    private final WechatIdentityMapper wechats;

    private final UserDictionaryMapper dictionaries;

    private final UserLockMapper locks;

    /** 密码身份的内部不可变快照。 */
    public record Password(Long userId, String hash, int failures, Instant lockedUntil) {}

    /** 微信身份的内部不可变快照。 */
    public record Wechat(Long userId, String channel) {}

    /** 创建存储适配器。 */
    public UserRepository(UserMapper mapper, PasswordIdentityMapper passwords,
            WechatIdentityMapper wechats, UserDictionaryMapper dictionaries, UserLockMapper locks) {
        this.mapper = mapper;
        this.passwords = passwords;
        this.wechats = wechats;
        this.dictionaries = dictionaries;
        this.locks = locks;
    }

    /** 按主键查询用户，未找到返回 null。 */
    public User user(Long id) {
        return toDomain(mapper.selectById(id));
    }

    /** 按开放平台及 UnionID 查询用户。 */
    public User union(String platform, String unionid) {
        return toDomain(mapper.selectOne(new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getWechatPlatformKey, platform)
                .eq(UserEntity::getWechatUnionid, unionid)));
    }

    /** 获取事务级协调锁，必须在事务内调用。 */
    public void lock(String key) {
        locks.lock(key);
    }

    /** 检查启用字典项并兼容旧版字段。 */
    public boolean enabled(String type, String code) {
        return dictionaries.enabled(type, code);
    }

    /** 创建用户并返回数据库生成的主键。 */
    public Long create(String nickname) {
        return mapper.create(nickname);
    }

    /** 锁定并读取密码身份。 */
    public Password password(String normalized) {
        PasswordIdentityEntity entity = passwords.password(normalized);
        return entity == null ? null : new Password(entity.getUserId(), entity.getPasswordHash(),
                entity.getFailedAttempts(), entity.getLockedUntil());
    }

    /** 新增密码身份。 */
    public void password(Long userId, String hash) {
        PasswordIdentityEntity entity = new PasswordIdentityEntity();
        entity.setUserId(userId);
        entity.setPasswordHash(hash);
        passwords.insert(entity);
    }

    /** 查询登录名归属。 */
    public Long loginNameOwner(String normalized) {
        return mapper.loginNameOwner(normalized);
    }

    /** 更新登录名并推进版本号。 */
    public void loginName(Long userId, String login, String normalized) {
        mapper.loginName(userId, login, normalized);
    }

    /** 更新失败次数并允许清空锁定时间。 */
    public void failed(Long userId, int failures, Instant until) {
        passwords.failed(userId, failures, until);
    }

    /** 记录成功登录。 */
    public void success(Long userId) {
        mapper.success(userId);
    }

    /** 查询微信应用身份。 */
    public Wechat wechat(String appId, String openid) {
        WechatIdentityEntity entity = wechats.selectOne(new LambdaQueryWrapper<WechatIdentityEntity>()
                .eq(WechatIdentityEntity::getAppId, appId)
                .eq(WechatIdentityEntity::getOpenid, openid));
        return entity == null ? null : new Wechat(entity.getUserId(), entity.getChannel());
    }

    /** 绑定微信统一身份。 */
    public void union(Long userId, String platform, String unionid) {
        mapper.bindUnion(userId, platform, unionid);
    }

    /** 新增微信应用身份。 */
    public void wechat(Long userId, String channel, String appId, String openid) {
        wechats.insertWechat(userId, channel, appId, openid);
    }

    /** 更新微信身份登录时间。 */
    public void wechatSuccess(String appId, String openid) {
        wechats.wechatSuccess(appId, openid);
    }

    private static User toDomain(UserEntity entity) {
        return entity == null ? null : entity.toDomain();
    }
}
