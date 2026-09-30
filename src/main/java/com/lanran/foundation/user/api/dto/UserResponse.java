package com.lanran.foundation.user.api.dto;

import java.util.UUID;

/** 对外返回的用户资料，不包含密码哈希和微信身份标识。 */
public class UserResponse {

    /** 用户主键。 */
    private final UUID id;

    /** 昵称。 */
    private final String nickname;

    /** 头像地址。 */
    private final String avatarUrl;

    /** 用户状态，引用 user_status 字典。 */
    private final String status;

    /** 创建响应对象。 */
    public UserResponse(UUID id, String nickname, String avatarUrl, String status) {
        this.id = id;
        this.nickname = nickname;
        this.avatarUrl = avatarUrl;
        this.status = status;
    }

    /** 返回用户主键。 */
    public UUID getId() {
        return id;
    }

    /** 返回昵称。 */
    public String getNickname() {
        return nickname;
    }

    /** 返回头像地址。 */
    public String getAvatarUrl() {
        return avatarUrl;
    }

    /** 返回用户状态，引用 user_status 字典。 */
    public String getStatus() {
        return status;
    }
}
