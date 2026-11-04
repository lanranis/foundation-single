package com.lanran.foundation.user.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;

/** tusr_wechat_identity 的持久化实体，数据库默认值在插入时保留。 */
@Getter
@Setter
@TableName(value = "tusr_wechat_identity", schema = "public")
public class WechatIdentityEntity {

    /** 供 MyBatis 反射实例化；字段通过 Lombok 生成的访问器赋值，不另提供全参构造器。 */
    public WechatIdentityEntity() {
    }

    /** 数据库自增主键。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 稳定的内部用户主键。 */
    private Long userId;

    /** 微信渠道字典类型。 */
    private String channelType;

    /** 微信登录渠道编码。 */
    private String channel;

    /** 微信应用标识。 */
    private String appId;

    /** 应用内微信用户标识。 */
    private String openid;

    /** 最近成功登录时间。 */
    private Instant lastLoginAt;

    /** 创建时间。 */
    private Instant createdAt;

    /** 更新时间。 */
    private Instant updatedAt;
}
