package com.lanran.foundation.user.api.dto.response;

/** 微信网站扫码授权入口。 */
public class WechatAuthorizationResponse {

    /** 包含一次性 state 的微信授权 URL。 */
    private final String authorizationUrl;

    /** 创建响应对象。 */
    public WechatAuthorizationResponse(String authorizationUrl) {
        this.authorizationUrl = authorizationUrl;
    }

    /** 返回包含一次性 state 的微信授权 URL。 */
    public String getAuthorizationUrl() {
        return authorizationUrl;
    }
}
