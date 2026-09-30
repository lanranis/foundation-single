package com.lanran.foundation.user.api.dto.response;

/** 对外返回的用户资料，不包含密码哈希和微信身份标识。 */
public class UserResponse {

    /** 可修改的登录名，微信首次登录时允许为空；不代表永久身份。 */
    private final String loginName;

    /** 昵称。 */
    private final String nickname;

    /** 头像地址。 */
    private final String avatarUrl;

    /** 用户状态，引用 user_status 字典。 */
    private final String status;

    /** 创建响应对象。 */
    public UserResponse(String loginName, String nickname, String avatarUrl, String status) {
        this.loginName = loginName;
        this.nickname = nickname;
        this.avatarUrl = avatarUrl;
        this.status = status;
    }

    /** 返回当前登录名。 */
    public String getLoginName() {
        return loginName;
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
