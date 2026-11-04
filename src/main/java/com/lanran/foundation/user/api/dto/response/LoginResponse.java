package com.lanran.foundation.user.api.dto.response;

import java.time.Instant;

/** 登录结果及短期访问凭证。 */
public class LoginResponse {

    /** 访问凭证，后续请求通过 Authorization 传递。 */
    private final String accessToken;

    /** 凭证类型，当前为 Bearer。 */
    private final String tokenType;

    /** 凭证失效时刻。 */
    private final Instant expiresAt;

    /** 用户公开资料。 */
    private final UserResponse user;

    /**
     * 创建响应对象。
     *
     * @param accessToken 随机访问凭证，客户端后续请求通过 Authorization 头回传
     * @param tokenType 凭证类型，当前固定为 Bearer
     * @param expiresAt 凭证失效时刻
     * @param user 用户公开资料
     */
    public LoginResponse(
            String accessToken, String tokenType, Instant expiresAt, UserResponse user) {
        this.accessToken = accessToken;
        this.tokenType = tokenType;
        this.expiresAt = expiresAt;
        this.user = user;
    }

    /**
     * 返回访问凭证，后续请求通过 Authorization 传递。
     *
     * @return 随机访问凭证
     */
    public String getAccessToken() {
        return accessToken;
    }

    /**
     * 返回凭证类型，当前为 Bearer。
     *
     * @return 凭证类型标识
     */
    public String getTokenType() {
        return tokenType;
    }

    /**
     * 返回凭证失效时刻。
     *
     * @return 失效时刻
     */
    public Instant getExpiresAt() {
        return expiresAt;
    }

    /**
     * 返回用户公开资料。
     *
     * @return 不含内部主键与微信标识的用户资料
     */
    public UserResponse getUser() {
        return user;
    }
}
