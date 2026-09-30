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

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    @Profile("supabase")
    TransactionTemplate transactions(PlatformTransactionManager manager) {
        return new TransactionTemplate(manager);
    }

    @Bean
    @Profile("!supabase")
    SecurityFilterChain noDatabase(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(a -> a.anyRequest().permitAll()).build();
    }

    @Bean
    @Profile("supabase")
    SecurityFilterChain authentication(HttpSecurity http, LoginSessions sessions, AuthService auth)
            throws Exception {
        return http.csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable())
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
                .exceptionHandling(
                        e ->
                                e.authenticationEntryPoint((q, r, x) -> error(r, 401, "需要有效的登录凭证"))
                                        .accessDeniedHandler((q, r, x) -> error(r, 403, "无访问权限")))
                .addFilterBefore(
                        new BearerFilter(sessions, auth),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new LoginThrottle(), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    static void error(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"message\":\"" + message + "\"}");
    }

    private static final class BearerFilter extends OncePerRequestFilter {
        private final LoginSessions sessions;

        private final AuthService auth;

        BearerFilter(LoginSessions sessions, AuthService auth) {
            this.sessions = sessions;
            this.auth = auth;
        }

        @Override
        protected void doFilterInternal(
                HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String value = request.getHeader("Authorization");
            if (value != null) {
                var id = value.startsWith("Bearer ") ? sessions.resolve(value.substring(7)) : null;
                if (id == null) {
                    error(response, 401, "登录凭证无效或已过期");
                    return;
                }
                try {
                    auth.active(id);
                } catch (AuthFailure e) {
                    error(response, 403, "用户不可用");
                    return;
                } catch (org.springframework.dao.DataAccessException e) {
                    error(response, 503, "数据库暂不可用");
                    return;
                }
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
        private record Window(long start, int count) {}

        private final java.util.Map<String, Window> windows = new java.util.HashMap<>();

        private synchronized boolean allowed(String ip) {
            long now = System.currentTimeMillis();
            windows.entrySet().removeIf(e -> now - e.getValue().start() >= 60000);
            Window old = windows.get(ip);
            if (old == null && windows.size() >= 10000) {
                return false;
            }
            Window next =
                    old == null ? new Window(now, 1) : new Window(old.start(), old.count() + 1);
            windows.put(ip, next);
            return next.count() <= 30;
        }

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
