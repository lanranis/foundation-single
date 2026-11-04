package com.lanran.foundation.user.infrastructure.config;

import com.lanran.foundation.user.application.AuthFailure;
import com.lanran.foundation.user.application.AuthService;
import com.lanran.foundation.user.application.LoginSessions;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/** 单机初版认证配置：密码哈希、事务、Bearer 鉴权和来源限速。 */
@Configuration
public class AuthConfiguration {

    /** 由 Spring 容器实例化；本类只声明 Bean，不持有任何状态。 */
    public AuthConfiguration() {}

    /**
     * 提供带算法标识的委托密码编码器。
     *
     * <p>委托编码器把算法名写进哈希前缀，因此后续更换算法时旧哈希仍可校验，
     * 无需强制全量重置密码。本 Bean 不区分 profile，无数据库的默认启动方式同样能装配。
     *
     * @return 密码编码器
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /**
     * 提供编程式事务模板，由认证业务显式控制事务边界。
     *
     * <p>不用声明式 {@code @Transactional}，是因为登录失败计数必须在事务提交后才能抛异常；
     * 若在事务内抛出，回滚会一并抹掉失败次数，锁定机制将失效。
     *
     * @param manager Spring 事务管理器
     * @return 事务模板
     */
    @Bean
    @Profile("supabase")
    TransactionTemplate transactions(PlatformTransactionManager manager) {
        return new TransactionTemplate(manager);
    }

    /**
     * 未启用数据库时放行全部请求，保证模板可无依赖直接启动。
     *
     * <p>此时认证相关的 Bean 均不注册，应用只提供基础运行环境。
     *
     * @param http Spring Security 的 HTTP 配置入口
     * @return 放行全部请求的过滤器链
     * @throws Exception 构建过滤器链失败时抛出
     */
    @Bean
    @Profile("!supabase")
    SecurityFilterChain noDatabase(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(a -> a.anyRequest().permitAll()).build();
    }

    /**
     * 启用数据库时的认证过滤器链：无状态会话、Bearer 鉴权和来源限速。
     *
     * <p>关闭 CSRF 是因为鉴权依据为 Authorization 头中的 Bearer 凭证而非浏览器自动携带的
     * Cookie，跨站请求无法带上该头；关闭请求缓存是因为无状态认证下不存在“登录后重定向回
     * 原地址”的流程，缓存未授权请求只会占用内存。
     *
     * <p>此处的 {@code STATELESS} 只约束 Spring Security 自身不使用 HttpSession 存储安全上下文，
     * 不影响控制器为微信网站授权流程自行创建的 Servlet Session。
     *
     * @param http Spring Security 的 HTTP 配置入口
     * @param sessions 单机访问凭证会话
     * @param auth 认证业务，用于每次请求复核用户可用性
     * @return 认证过滤器链
     * @throws Exception 构建过滤器链失败时抛出
     */
    @Bean
    @Profile("supabase")
    SecurityFilterChain authentication(HttpSecurity http, LoginSessions sessions, AuthService auth) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(RequestCacheConfigurer::disable)
                // 注册、登录、微信授权入口及容器错误页无需凭证；
                // 其余 /api/** 要求已认证；非 /api 路径全部放行，留给静态资源和健康检查。
                // 匹配顺序敏感：先列公开入口，再用 /api/** 兜底，不可颠倒。
                .authorizeHttpRequests(
                        a ->
                                a.requestMatchers(
                                                "/api/auth/register",
                                                "/api/auth/login",
                                                "/api/auth/wechat/mini-program",
                                                "/api/auth/wechat/website/authorize",
                                                "/api/auth/wechat/website/callback",
                                                "/error")
                                        .permitAll()
                                        .requestMatchers("/api/**")
                                        .authenticated()
                                        .anyRequest()
                                        .permitAll())
                // 过滤器链上的拒绝不走 @RestControllerAdvice，需在此直接返回 JSON 错误体，
                // 避免默认行为返回 302 重定向或 HTML 错误页。
                .exceptionHandling(
                        e ->
                                e.authenticationEntryPoint((q, r, x) -> error(r, 401, "需要有效的登录凭证"))
                                        .accessDeniedHandler((q, r, x) -> error(r, 403, "无访问权限")))
                // 两个自定义过滤器都插在用户名密码认证过滤器之前；
                // 限速先于鉴权执行，避免无效凭证消耗数据库查询。
                .addFilterBefore(
                        new BearerFilter(sessions, auth),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new LoginThrottle(), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    /**
     * 直接写出统一格式的错误响应，供过滤器链在容器层拦截时使用。
     *
     * <p>过滤器中抛出的异常不会被 {@code @RestControllerAdvice} 捕获，因此需要自行写出响应体，
     * 以保持与控制器异常处理一致的 {@code {"message": "..."}} 结构。
     *
     * @param response 待写入的 HTTP 响应
     * @param status 响应状态码
     * @param message 可安全对外展示的提示；本方法直接拼接字符串而不做 JSON 转义，
     *     调用方必须传入不含引号、反斜杠和控制字符的固定文案
     * @throws IOException 写出响应失败时抛出
     */
    static void error(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"message\":\"" + message + "\"}");
    }

    /**
     * 解析 Bearer 凭证并填充安全上下文的过滤器。
     *
     * <p>每次请求都复核用户状态与字典启用状态，使管理员停用用户后已有凭证立即失效，
     * 不必等待凭证自然过期。
     */
    private static final class BearerFilter extends OncePerRequestFilter {

        /** 单机访问凭证会话。 */
        private final LoginSessions sessions;

        /** 认证业务，用于复核用户可用性。 */
        private final AuthService auth;

        /**
         * 创建过滤器。
         *
         * @param sessions 单机访问凭证会话
         * @param auth 认证业务
         */
        BearerFilter(LoginSessions sessions, AuthService auth) {
            this.sessions = sessions;
            this.auth = auth;
        }

        /**
         * 校验 Authorization 头中的 Bearer 凭证，通过后把用户主键写入安全上下文。
         *
         * <p>未携带 Authorization 头时直接放行，由后续授权规则判定是否需要认证并返回 401，
         * 以保证公开接口不受影响；携带了头但凭证无效时立即拒绝，避免降级为匿名身份后
         * 意外穿透到受保护接口。安全上下文中只保存用户主键字符串，不保存任何用户资料。
         */
        @Override
        protected void doFilterInternal(
                HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String value = request.getHeader("Authorization");
            if (value != null) {
                // 只接受 Bearer 方案；其他方案视为无效凭证而不是忽略，
                // 避免客户端误用 Basic 等方案时被当成匿名请求处理。
                var id = value.startsWith("Bearer ") ? sessions.resolve(value.substring(7)) : null;
                if (id == null) {
                    error(response, 401, "登录凭证无效或已过期");
                    return;
                }
                try {
                    // 凭证有效不等于用户仍可用，每次请求重新校验状态与字典。
                    auth.active(id);
                } catch (AuthFailure e) {
                    error(response, 403, "用户不可用");
                    return;
                } catch (org.springframework.dao.DataAccessException e) {
                    error(response, 503, "数据库暂不可用");
                    return;
                }
                // 以用户主键字符串作为 principal，不授予任何权限角色；
                // 控制器通过 authentication.getName() 取回主键并自行转换。
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(
                        new UsernamePasswordAuthenticationToken(id.toString(), null, List.of()));
                SecurityContextHolder.setContext(context);
            }
            chain.doFilter(request, response);
        }
    }

    /** 单机初版按来源限速，不信任客户端提交的 X-Forwarded-For。 */
    private static final class LoginThrottle extends OncePerRequestFilter {

        /** 固定窗口的起始时刻与累计请求数。 */
        private record Window(long start, int count) {}

        /** 按来源地址记录的限速窗口，仅在当前过滤器实例内共享。 */
        private final java.util.Map<String, Window> windows = new java.util.HashMap<>();

        /**
         * 判定来源地址在当前窗口内是否仍允许请求。
         *
         * <p>采用固定窗口算法：窗口满六十秒后整体重置，因此边界处理论上允许短时突发六十次，
         * 单机初版接受该误差以换取实现简单。整个方法加锁，同时保护非线程安全的 HashMap。
         *
         * @param ip 客户端直连来源地址
         * @return 当前窗口内累计请求数不超过三十次时返回 true
         */
        private synchronized boolean allowed(String ip) {
            long now = System.currentTimeMillis();
            // 顺带清理已结束的窗口，避免长期运行后条目无界增长。
            windows.entrySet().removeIf(e -> now - e.getValue().start() >= 60000);
            Window old = windows.get(ip);
            // 新来源在条目数达上限时直接拒绝，防止伪造大量来源地址耗尽内存。
            if (old == null && windows.size() >= 10000) {
                return false;
            }
            // 已有窗口沿用原始起点累加，新窗口从当前时刻开始计数。
            Window next =
                    old == null ? new Window(now, 1) : new Window(old.start(), old.count() + 1);
            windows.put(ip, next);
            return next.count() <= 30;
        }

        /**
         * 仅对认证接口限速，超限直接返回 429。
         *
         * <p>使用 {@code getRemoteAddr()} 取直连地址而不解析 X-Forwarded-For，因为该头可被客户端
         * 伪造，据此限速会被轻易绕过；反向代理部署时需按实际代理规则调整取值方式。
         */
        @Override
        protected void doFilterInternal(
                HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            if (request.getServletPath().startsWith("/api/auth/")
                    && !allowed(request.getRemoteAddr())) {
                error(response, 429, "请求过于频繁，请稍后重试");
                return;
            }
            chain.doFilter(request, response);
        }
    }
}
