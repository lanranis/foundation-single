package com.lanran.foundation.user.domain;

/**
 * 用户资料的不可变领域快照，由持久层转换得到；不属于 ORM 实体。
 *
 * <p>本快照不包含 MyBatis 注解，也不包含密码哈希和微信 OpenID；
 * 后者只在持久层内部使用，避免领域对象携带敏感信息。
 *
 * @param id 内部用户主键，仅用于关联、会话和授权，不在公开响应中返回
 * @param loginName 可修改的全局唯一登录名；微信首次登录时为 null，不是永久身份编号
 * @param nickname 用户昵称
 * @param avatarUrl 头像地址
 * @param status 用户状态，取值来自 user_status 字典
 * @param wechatPlatformKey 已绑定的微信开放平台标识；未绑定微信时为 null
 * @param wechatUnionid 开放平台内跨应用统一标识；未绑定或微信未返回时为 null
 */
public record User(
        Long id,
        String loginName,
        String nickname,
        String avatarUrl,
        String status,
        String wechatPlatformKey,
        String wechatUnionid) {}
