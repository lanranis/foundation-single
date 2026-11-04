package com.lanran.foundation.user.api;

import com.lanran.foundation.user.api.dto.request.LoginNameRequest;
import com.lanran.foundation.user.api.dto.response.LoginResponse;
import com.lanran.foundation.user.api.dto.request.PasswordLoginRequest;
import com.lanran.foundation.user.api.dto.response.UserResponse;
import com.lanran.foundation.user.api.dto.response.WechatAuthorizationResponse;
import com.lanran.foundation.user.api.dto.request.WechatCodeRequest;
import com.lanran.foundation.user.application.AuthFailure;
import com.lanran.foundation.user.application.AuthService;
import com.lanran.foundation.user.application.LoginSessions;
import com.lanran.foundation.user.domain.User;
import com.lanran.foundation.user.infrastructure.wechat.WechatClient;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

/**
 * 账号密码、微信小程序及微信网站扫码登录接口。
 *
 * <p>请求 DTO 位于 api.dto.request，响应 DTO 位于 api.dto.response；Controller 负责请求校验和授权状态， 用户身份、字典检查及绑定规则由 AuthService 处理。
 */
@RestController
@RequestMapping("/api/auth")
@Profile("supabase")
@Validated
public class AuthController {

    /**
     * 保存在服务端 HTTP Session 中的一次性授权状态，不是数据库实体。
     *
     * @param value 随机生成的一次性状态值，回调时须原样匹配
     * @param expiresAt 失效时刻，超过后即使匹配也拒绝
     * @param bindingUser 授权时已登录的用户主键；为 null 表示普通扫码登录
     */
    private record WebsiteState(String value, Instant expiresAt, Long bindingUser) {}

    /** 用户认证与绑定业务。 */
    private final AuthService auth;

    /** 单机访问凭证会话。 */
    private final LoginSessions sessions;

    /** 微信服务端身份验证适配器。 */
    private final WechatClient wechat;

    /**
     * 注入认证、会话和微信适配能力。
     *
     * @param auth 用户认证与绑定业务
     * @param sessions 单机访问凭证会话
     * @param wechat 微信服务端身份验证适配器
     */
    public AuthController(AuthService auth, LoginSessions sessions, WechatClient wechat) {
        this.auth = auth;
        this.sessions = sessions;
        this.wechat = wechat;
    }

    /**
     * 注册账号密码用户，成功返回 201；重复账号返回 409。
     *
     * @param request 注册请求，含登录名与原始密码
     * @return 新建用户的公开资料，不含内部主键
     */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody PasswordLoginRequest request) {
        return userResponse(auth.register(request.getLoginName(), request.getPassword()));
    }

    /**
     * 验证账号密码并签发短期 Bearer 凭证。
     *
     * @param request 登录请求，含登录名与原始密码
     * @return 访问凭证及用户公开资料
     */
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody PasswordLoginRequest request) {
        return response(auth.login(request.getLoginName(), request.getPassword()));
    }

    /**
     * 使用 wx.login 获取的 code 登录；微信身份验证通过后查找或创建用户。
     *
     * @param request 微信临时凭证请求
     * @return 访问凭证及用户公开资料
     */
    @PostMapping("/wechat/mini-program")
    public LoginResponse mini(@Valid @RequestBody WechatCodeRequest request) {
        return response(auth.wechat(wechat.mini(request.getCode()), null));
    }

    /**
     * 将已经验证的小程序微信身份绑定到当前登录用户，拒绝跨用户冲突。
     *
     * @param request 微信临时凭证请求
     * @param authentication 当前已认证身份，principal 为用户主键字符串
     * @return 绑定后的用户公开资料
     */
    @PostMapping("/wechat/mini-program/bind")
    public UserResponse bindMini(
            @Valid @RequestBody WechatCodeRequest request, Authentication authentication) {
        return userResponse(
                auth.wechat(
                        wechat.mini(request.getCode()), Long.valueOf(authentication.getName())));
    }

    /**
     * 创建网站扫码登录授权地址，浏览器需保留本次响应的 Session Cookie。
     *
     * @param request 当前 HTTP 请求，用于读写保存 state 的 Servlet Session
     * @return 含一次性 state 的微信授权地址
     */
    @GetMapping("/wechat/website/authorize")
    public WechatAuthorizationResponse website(HttpServletRequest request) {
        return authorize(request, null);
    }

    /**
     * 为当前登录用户创建微信网站身份绑定授权地址。
     *
     * @param request 当前 HTTP 请求，用于读写保存 state 的 Servlet Session
     * @param authentication 当前已认证身份，principal 为用户主键字符串
     * @return 含一次性 state 的微信授权地址，回调时沿用本次绑定的用户
     */
    @PostMapping("/wechat/website/bind/authorize")
    public WechatAuthorizationResponse bindWebsite(
            HttpServletRequest request, Authentication authentication) {
        return authorize(request, Long.valueOf(authentication.getName()));
    }

    /**
     * 生成五分钟有效的一次性 state，并绑定到当前浏览器会话。
     *
     * @param request 当前 HTTP 请求，state 写入其 Servlet Session
     * @param bindingUser 需要绑定的用户主键；为 null 表示普通扫码登录，允许自动建号
     * @return 含一次性 state 的微信授权地址
     */
    private WechatAuthorizationResponse authorize(HttpServletRequest request, Long bindingUser) {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String url = wechat.authorizationUrl(value);
        // state 必须与会话绑定而不是随 URL 无状态传递，才能防止攻击者把自己的
        // 授权回调强加到受害者会话上；同一会话同时只保留一个待用 state。
        request.getSession(true)
                .setAttribute(
                        "wechat_state",
                        new WebsiteState(value, Instant.now().plusSeconds(300), bindingUser));
        return new WechatAuthorizationResponse(url);
    }

    /**
     * 校验并消费授权 state，再通过微信服务端验证 code，签发本系统凭证。
     *
     * @param code 微信回调携带的授权码
     * @param state 微信原样回传的一次性防伪状态值
     * @param request 当前 HTTP 请求，用于读取并清除会话中的 state
     * @return 访问凭证及用户公开资料
     * @throws AuthFailure 会话缺失或 state 不匹配、已过期时返回 401
     */
    @GetMapping("/wechat/website/callback")
    public LoginResponse callback(
            @RequestParam @NotBlank @Size(max = 512) String code,
            @RequestParam @NotBlank @Size(max = 128) String state,
            HttpServletRequest request) {
        var session = request.getSession(false);
        if (session == null) {
            throw new AuthFailure(HttpStatus.UNAUTHORIZED, "微信授权状态无效");
        }
        WebsiteState saved;
        // 对会话对象加锁后再校验并移除，保证“校验 + 消费”是原子操作，
        // 避免同一个 state 被并发重放两次而签发出两个凭证。
        synchronized (session) {
            Object value = session.getAttribute("wechat_state");
            if (!(value instanceof WebsiteState s)
                    || !s.value().equals(state)
                    || !s.expiresAt().isAfter(Instant.now())) {
                throw new AuthFailure(HttpStatus.UNAUTHORIZED, "微信授权状态无效或已过期");
            }
            saved = s;
            session.removeAttribute("wechat_state");
        }
        return response(auth.wechat(wechat.website(code), saved.bindingUser()));
    }

    /**
     * 返回当前有效登录用户的公开资料。
     *
     * @param authentication 当前已认证身份，principal 为用户主键字符串
     * @return 用户公开资料，不含内部主键与微信标识
     */
    @GetMapping("/me")
    public UserResponse me(Authentication authentication) {
        return userResponse(auth.active(Long.valueOf(authentication.getName())));
    }

    /**
     * 当前登录用户设置或修改登录名，不接受客户端指定用户主键。
     *
     * @param request 含目标登录名的请求
     * @param authentication 当前已认证身份，principal 为用户主键字符串
     * @return 修改后的用户公开资料
     */
    @PutMapping("/me/login-name")
    public UserResponse changeLoginName(
            @Valid @RequestBody LoginNameRequest request, Authentication authentication) {
        return userResponse(
                auth.changeLoginName(
                        Long.valueOf(authentication.getName()), request.getLoginName()));
    }

    /**
     * 撤销当前 Bearer 凭证，成功返回 204。
     *
     * <p>只撤销本次请求携带的凭证，同一用户在其他设备上的会话不受影响。
     *
     * @param request 当前 HTTP 请求，从其 Authorization 头取出待撤销凭证
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        sessions.revoke(header.substring(7));
    }

    /**
     * 在用户认证成功后创建会话和统一登录响应。
     *
     * @param user 认证通过的用户领域快照
     * @return 含访问凭证与用户公开资料的登录响应
     */
    private LoginResponse response(User user) {
        var token = sessions.issue(user.id());
        return new LoginResponse(token.token(), "Bearer", token.expiresAt(), userResponse(user));
    }

    /**
     * 映射公开资料，隔离内部微信标识。
     *
     * @param user 用户领域快照
     * @return 对外响应模型，不含内部主键、UnionID 等敏感字段
     */
    private static UserResponse userResponse(User user) {
        return new UserResponse(user.loginName(), user.nickname(), user.avatarUrl(), user.status());
    }
}
