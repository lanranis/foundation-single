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

    /**
     * 微信服务端验证通过的身份信息。
     *
     * <p>只承载身份标识，不含 access_token、session_key 等敏感临时凭证。
     *
     * @param channel 登录渠道编码，对应 wechat_channel 字典
     * @param platform 开放平台账号标识，由本项目配置定义
     * @param appId 产生该身份的微信应用标识
     * @param openid 应用内微信用户标识，必定非空
     * @param unionid 开放平台内跨应用统一标识；微信未返回或返回空白时为 null
     */
    public record Identity(
            String channel, String platform, String appId, String openid, String unionid) {}

    /** 指向微信开放接口的 HTTP 客户端，已配置连接与读取超时。 */
    private final RestClient http;

    /** 使用独立 JSON 解析器兼容微信返回 application/json 或 text/plain 的响应。 */
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** 开放平台账号标识，用于隔离不同主体的 UnionID 命名空间。 */
    private final String platform;

    /** 小程序 AppID。 */
    private final String miniId;

    /** 小程序 AppSecret；属敏感配置，不得写入日志或异常消息。 */
    private final String miniSecret;

    /** 网站应用 AppID。 */
    private final String websiteId;

    /** 网站应用 AppSecret；属敏感配置，不得写入日志或异常消息。 */
    private final String websiteSecret;

    /** 网站应用扫码授权回调地址，须与微信后台配置完全一致。 */
    private final String redirect;

    /**
     * 读取各微信应用凭据并构建带超时的 HTTP 客户端。
     *
     * <p>所有配置项默认取空串，缺失时不阻止应用启动，改由具体渠道被调用时返回 503，
     * 使未配置微信的环境仍能正常使用账号密码登录。
     *
     * @param platform 开放平台账号标识
     * @param miniId 小程序 AppID
     * @param miniSecret 小程序 AppSecret
     * @param websiteId 网站应用 AppID
     * @param websiteSecret 网站应用 AppSecret
     * @param redirect 网站应用扫码授权回调地址
     */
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
        // 连接 5 秒、读取 10 秒：微信接口偶发慢响应，
        // 设定超时上限避免登录请求长时间占用容器线程。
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

    /**
     * 用小程序临时 code 调用 code2Session，取得服务端验证的微信身份。
     *
     * @param code wx.login 返回的临时凭证，只能使用一次
     * @return 微信身份，channel 固定为 mini_program
     * @throws AuthFailure 渠道未配置返回 503，code 非法返回 400，请求失败返回 502，凭证无效返回 401
     */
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

    /**
     * 用网站授权 code 取得服务端验证的微信身份。
     *
     * @param code 扫码回调携带的授权码
     * @return 微信身份，channel 固定为 website
     * @throws AuthFailure 渠道未配置返回 503，code 非法返回 400，请求失败返回 502，凭证无效返回 401
     */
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

    /**
     * 生成 snsapi_login 授权 URL，state 由 Controller 与浏览器会话绑定。
     *
     * @param state 一次性防伪状态值，回调时原样返回并校验
     * @return 供浏览器跳转的微信扫码授权地址
     * @throws AuthFailure 网站应用未配置或缺少回调地址时返回 503
     */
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

    /**
     * 调用微信凭证交换接口并解析身份。
     *
     * @param channel 登录渠道编码
     * @param appId 发起请求的微信应用标识
     * @param path 含查询参数的完整请求路径，调用方须已完成 URL 编码
     * @return 解析出的微信身份
     * @throws AuthFailure 请求或解析失败返回 502，errcode 非零或缺少有效 openid 返回 401
     */
    // 反序列化到 Map 无法保留泛型实参，后续只按 Object 取值，故抑制未检查告警。
    @SuppressWarnings("unchecked")
    private Identity exchange(String channel, String appId, String path) {
        Map<String, Object> body;
        try {
            // 以字符串接收响应体再自行解析：微信可能返回 text/plain，
            // 交给 RestClient 的消息转换器会因 Content-Type 不匹配而解析失败。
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
        // 微信成功时不返回 errcode，仅失败时携带，因此只在非空时校验；
        // errcode 可能是数字或字符串，统一转字符串后比较。
        if (body == null
                || (body.get("errcode") != null && !"0".equals(body.get("errcode").toString()))
                || !(body.get("openid") instanceof String openid)
                || openid.isBlank()) {
            throw new AuthFailure(HttpStatus.UNAUTHORIZED, "微信登录凭证无效或已过期");
        }
        Object union = body.get("unionid");
        // 微信可能返回空串 unionid，统一归一化为 null，
        // 让上层只需判断 null 即可决定是否走跨应用关联。
        return new Identity(
                channel,
                platform,
                appId,
                openid,
                union instanceof String value && !value.isBlank() ? value : null);
    }

    /**
     * 校验当前渠道的开放平台标识与应用凭据均已配置。
     *
     * @param id 当前渠道的 AppID
     * @param secret 当前渠道的 AppSecret
     * @throws AuthFailure 任一配置为空白时返回 503
     */
    private void configured(String id, String secret) {
        if (platform.isBlank() || id.isBlank() || secret.isBlank()) {
            throw new AuthFailure(HttpStatus.SERVICE_UNAVAILABLE, "尚未配置此微信登录渠道");
        }
    }

    /**
     * 校验微信临时凭证的取值范围。
     *
     * @param code 客户端提交的临时凭证，允许为 null
     * @throws AuthFailure 为空白或超过 512 字符时返回 400
     */
    private static void code(String code) {
        // 长度上限避免超长输入被拼接进外部请求 URL，同时与请求 DTO 的校验保持一致。
        if (code == null || code.isBlank() || code.length() > 512) {
            throw new AuthFailure(HttpStatus.BAD_REQUEST, "微信 code 无效");
        }
    }

    /**
     * 按 UTF-8 对查询参数取值做 URL 编码。
     *
     * @param text 待编码的原始文本
     * @return 可安全拼接进查询字符串的编码结果
     */
    private static String enc(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}
