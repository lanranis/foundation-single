package com.lanran.foundation.user.domain;

/** 用户资料的不可变领域快照，由持久层转换得到；不属于 ORM 实体。 */
public record User(
        Long id,
        String loginName,
        String nickname,
        String avatarUrl,
        String status,
        String wechatPlatformKey,
        String wechatUnionid) {}
