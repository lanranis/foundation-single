package com.lanran.foundation.user.api.dto.response;

/** 微信网站扫码授权入口。 */
public class WechatAuthorizationResponse {

    /** 包含一次性 state 的微信授权 URL。 */
    private final String authorizationUrl;

    /**
     * 创建响应对象。
     *
     * @param authorizationUrl 含一次性 state 的微信授权地址
     */
    public WechatAuthorizationResponse(String authorizationUrl) {
        this.authorizationUrl = authorizationUrl;
    }

    /**
     * 返回包含一次性 state 的微信授权 URL。
     *
     * <p>浏览器访问该地址时必须携带本次响应的 Session Cookie，否则回调无法校验 state。
     *
     * @return 微信扫码授权地址
     */
    public String getAuthorizationUrl() {
        return authorizationUrl;
    }
}
