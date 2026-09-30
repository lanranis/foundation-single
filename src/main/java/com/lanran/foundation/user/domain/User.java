package com.lanran.foundation.user.domain;

import java.util.UUID;

/** 用户资料的不可变领域快照，由 JDBC 映射得到；不属于 ORM 实体。 */
public record User(
        UUID id,
        String nickname,
        String avatarUrl,
        String status,
        String wechatPlatformKey,
        String wechatUnionid) {}
