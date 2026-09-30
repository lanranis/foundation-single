package com.lanran.foundation.user.infrastructure.wechat;

import com.lanran.foundation.user.application.AuthFailure;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** 微信服务端凭证交换适配器，不存储临时微信 Token 或 session_key。 */
@Component
@Profile("supabase")
public class WechatClient {

    public record Identity(
            String channel, String platform, String appId, String openid, String unionid) {}

    private final RestClient http;

    /** 使用独立 JSON 解析器兼容微信返回 application/json 或 text/plain 的响应。 */
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final String platform;

    private final String miniId;

    private final String miniSecret;

    private final String websiteId;

    private final String websiteSecret;

    private final String redirect;

    public WechatClient(
            @Value("${foundation.wechat.platform-key:}") String platform,
            @Value("${foundation.wechat.mini-program.app-id:}") String miniId,
            @Value("${foundation.wechat.mini-program.app-secret:}") String miniSecret,
            @Value("${foundation.wechat.website.app-id:}") String websiteId,
            @Value("${foundation.wechat.website.app-secret:}") String websiteSecret,
            @Value("${foundation.wechat.website.redirect-uri:}") String redirect) {
        this.platform = platform;
        this.miniId = miniId;
        this.miniSecret = miniSecret;
        this.websiteId = websiteId;
        this.websiteSecret = websiteSecret;
        this.redirect = redirect;
        var factory =
                new JdkClientHttpRequestFactory(
                        java.net.http.HttpClient.newBuilder()
                                .connectTimeout(Duration.ofSeconds(5))
                                .build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        http =
                RestClient.builder()
                        .baseUrl("https://api.weixin.qq.com")
                        .requestFactory(factory)
                        .build();
    }

    /** 用小程序临时 code 调用 code2Session，取得服务端验证的微信身份。 */
    public Identity mini(String code) {
        configured(miniId, miniSecret);
        code(code);
        return exchange(
                "mini_program",
                miniId,
                "/sns/jscode2session?appid="
                        + enc(miniId)
                        + "&secret="
                        + enc(miniSecret)
                        + "&js_code="
                        + enc(code)
                        + "&grant_type=authorization_code");
    }

    /** 用网站授权 code 取得服务端验证的微信身份。 */
    public Identity website(String code) {
        configured(websiteId, websiteSecret);
        code(code);
        return exchange(
                "website",
                websiteId,
                "/sns/oauth2/access_token?appid="
                        + enc(websiteId)
                        + "&secret="
                        + enc(websiteSecret)
                        + "&code="
                        + enc(code)
                        + "&grant_type=authorization_code");
    }

    /** 生成 snsapi_login 授权 URL，state 由 Controller 与浏览器会话绑定。 */
    public String authorizationUrl(String state) {
        configured(websiteId, websiteSecret);
        if (redirect.isBlank()) {
            throw new AuthFailure(HttpStatus.SERVICE_UNAVAILABLE, "未配置微信网站回调地址");
        }
        return "https://open.weixin.qq.com/connect/qrconnect?appid="
                + enc(websiteId)
                + "&redirect_uri="
                + enc(redirect)
                + "&response_type=code&scope=snsapi_login&state="
                + enc(state)
                + "#wechat_redirect";
    }

    @SuppressWarnings("unchecked")
    private Identity exchange(String channel, String appId, String path) {
        Map<String, Object> body;
        try {
            String json =
                    http.get()
                            .uri(java.net.URI.create("https://api.weixin.qq.com" + path))
                            .retrieve()
                            .body(String.class);
            body = json == null ? null : JSON.readValue(json, Map.class);
        } catch (RuntimeException e) {
            // 原始异常可能包含带 secret 的请求 URL，不能向客户端或普通日志传播。
            throw new AuthFailure(HttpStatus.BAD_GATEWAY, "微信服务请求失败");
        }
        if (body == null
                || (body.get("errcode") != null && !"0".equals(body.get("errcode").toString()))
                || !(body.get("openid") instanceof String openid)
                || openid.isBlank()) {
            throw new AuthFailure(HttpStatus.UNAUTHORIZED, "微信登录凭证无效或已过期");
        }
        Object union = body.get("unionid");
        return new Identity(
                channel,
                platform,
                appId,
                openid,
                union instanceof String value && !value.isBlank() ? value : null);
    }

    private void configured(String id, String secret) {
        if (platform.isBlank() || id.isBlank() || secret.isBlank()) {
            throw new AuthFailure(HttpStatus.SERVICE_UNAVAILABLE, "尚未配置此微信登录渠道");
        }
    }

    private static void code(String code) {
        if (code == null || code.isBlank() || code.length() > 512) {
            throw new AuthFailure(HttpStatus.BAD_REQUEST, "微信 code 无效");
        }
    }

    private static String enc(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}
