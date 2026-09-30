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

    /** 保存在服务端 HTTP Session 中的一次性授权状态，不是数据库实体。 */
    private record WebsiteState(String value, Instant expiresAt, Long bindingUser) {}

    /** 用户认证与绑定业务。 */
    private final AuthService auth;

    /** 单机访问凭证会话。 */
    private final LoginSessions sessions;

    /** 微信服务端身份验证适配器。 */
    private final WechatClient wechat;

    /** 注入认证、会话和微信适配能力。 */
    public AuthController(AuthService auth, LoginSessions sessions, WechatClient wechat) {
        this.auth = auth;
        this.sessions = sessions;
        this.wechat = wechat;
    }

    /** 注册账号密码用户，成功返回 201；重复账号返回 409。 */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody PasswordLoginRequest request) {
        return userResponse(auth.register(request.getLoginName(), request.getPassword()));
    }

    /** 验证账号密码并签发短期 Bearer 凭证。 */
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody PasswordLoginRequest request) {
        return response(auth.login(request.getLoginName(), request.getPassword()));
    }

    /** 使用 wx.login 获取的 code 登录；微信身份验证通过后查找或创建用户。 */
    @PostMapping("/wechat/mini-program")
    public LoginResponse mini(@Valid @RequestBody WechatCodeRequest request) {
        return response(auth.wechat(wechat.mini(request.getCode()), null));
    }

    /** 将已经验证的小程序微信身份绑定到当前登录用户，拒绝跨用户冲突。 */
    @PostMapping("/wechat/mini-program/bind")
    public UserResponse bindMini(
            @Valid @RequestBody WechatCodeRequest request, Authentication authentication) {
        return userResponse(
                auth.wechat(
                        wechat.mini(request.getCode()), Long.valueOf(authentication.getName())));
    }

    /** 创建网站扫码登录授权地址，浏览器需保留本次响应的 Session Cookie。 */
    @GetMapping("/wechat/website/authorize")
    public WechatAuthorizationResponse website(HttpServletRequest request) {
        return authorize(request, null);
    }

    /** 为当前登录用户创建微信网站身份绑定授权地址。 */
    @PostMapping("/wechat/website/bind/authorize")
    public WechatAuthorizationResponse bindWebsite(
            HttpServletRequest request, Authentication authentication) {
        return authorize(request, Long.valueOf(authentication.getName()));
    }

    /** 生成五分钟有效的一次性 state，并绑定到当前浏览器会话。 */
    private WechatAuthorizationResponse authorize(HttpServletRequest request, Long bindingUser) {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String url = wechat.authorizationUrl(value);
        request.getSession(true)
                .setAttribute(
                        "wechat_state",
                        new WebsiteState(value, Instant.now().plusSeconds(300), bindingUser));
        return new WechatAuthorizationResponse(url);
    }

    /** 校验并消费授权 state，再通过微信服务端验证 code，签发本系统凭证。 */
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

    /** 返回当前有效登录用户的公开资料。 */
    @GetMapping("/me")
    public UserResponse me(Authentication authentication) {
        return userResponse(auth.active(Long.valueOf(authentication.getName())));
    }

    /** 当前登录用户设置或修改登录名，不接受客户端指定用户主键。 */
    @PutMapping("/me/login-name")
    public UserResponse changeLoginName(
            @Valid @RequestBody LoginNameRequest request, Authentication authentication) {
        return userResponse(
                auth.changeLoginName(
                        Long.valueOf(authentication.getName()), request.getLoginName()));
    }

    /** 撤销当前 Bearer 凭证，成功返回 204。 */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        sessions.revoke(header.substring(7));
    }

    /** 在用户认证成功后创建会话和统一登录响应。 */
    private LoginResponse response(User user) {
        var token = sessions.issue(user.id());
        return new LoginResponse(token.token(), "Bearer", token.expiresAt(), userResponse(user));
    }

    /** 映射公开资料，隔离内部微信标识。 */
    private static UserResponse userResponse(User user) {
        return new UserResponse(user.loginName(), user.nickname(), user.avatarUrl(), user.status());
    }
}
