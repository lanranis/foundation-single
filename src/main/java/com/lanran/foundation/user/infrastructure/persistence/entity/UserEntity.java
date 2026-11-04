package com.lanran.foundation.user.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lanran.foundation.user.domain.User;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;

/** tusr_user 的持久化实体，数据库默认值在插入时保留。 */
@Getter
@Setter
@TableName(value = "tusr_user", schema = "public")
public class UserEntity {

    /** 供 MyBatis 反射实例化；字段通过 Lombok 生成的访问器赋值，不另提供全参构造器。 */
    public UserEntity() {
    }

    /** 数据库自增主键。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 可修改的登录名。 */
    private String loginName;

    /** 规范化登录名，用于唯一性比较。 */
    private String normalizedLoginName;

    /** 用户昵称。 */
    private String nickname;

    /** 头像地址。 */
    private String avatarUrl;

    /** 用户状态字典类型。 */
    private String statusType;

    /** 用户状态编码。 */
    private String status;

    /** 微信开放平台标识。 */
    private String wechatPlatformKey;

    /** 微信跨应用统一标识。 */
    private String wechatUnionid;

    /** 最近成功登录时间。 */
    private Instant lastLoginAt;

    /** 创建时间。 */
    private Instant createdAt;

    /** 更新时间。 */
    private Instant updatedAt;

    /** 版本计数，当前不执行乐观锁比对。 */
    private Integer version;

    /**
     * 转换为领域快照。
     *
     * <p>不携带规范化登录名、状态字典类型、各时间戳和版本号等持久化字段，
     * 避免领域对象泄露存储细节。
     *
     * @return 用户领域快照
     */
    public User toDomain() {
        return new User(id, loginName, nickname, avatarUrl, status, wechatPlatformKey, wechatUnionid);
    }
}
