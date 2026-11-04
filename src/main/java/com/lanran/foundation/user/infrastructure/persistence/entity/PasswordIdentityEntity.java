package com.lanran.foundation.user.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;

/** tusr_password_identity 的持久化实体，数据库默认值在插入时保留。 */
@Getter
@Setter
@TableName(value = "tusr_password_identity", schema = "public")
public class PasswordIdentityEntity {

    /** 供 MyBatis 反射实例化；字段通过 Lombok 生成的访问器赋值，不另提供全参构造器。 */
    public PasswordIdentityEntity() {
    }

    /** 数据库自增主键。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 稳定的内部用户主键。 */
    private Long userId;

    /** 带算法前缀的密码哈希。 */
    private String passwordHash;

    /** 密码设置或修改时间。 */
    private Instant passwordChangedAt;

    /** 连续密码失败次数。 */
    private Integer failedAttempts;

    /** 锁定截止时间，允许为空。 */
    private Instant lockedUntil;

    /** 创建时间。 */
    private Instant createdAt;

    /** 更新时间。 */
    private Instant updatedAt;
}
