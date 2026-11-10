package com.lanran.foundation.user.api;

import com.lanran.foundation.user.application.AuthFailure;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * 认证接口的业务异常映射。
 *
 * <p>框架级通用异常（参数校验、JSON 解析、唯一约束冲突、数据库故障）已由
 * {@code support.web.GlobalExceptionHandler} 全局处理，本类只保留带业务语义的
 * {@link AuthFailure}。业务异常映射必须留在业务域内，因为 {@code support} 不得依赖具体业务包。
 *
 * <p>响应体与全局处理器保持一致的 {@code {"message": "..."}} 结构，
 * 不暴露数据库报文或原始密码。
 */
@RestControllerAdvice(assignableTypes = AuthController.class)
public class AuthErrors {

    /** 由 Spring 容器实例化；本类只做异常映射，不持有任何状态或依赖。 */
    public AuthErrors() {}

    /**
     * 业务认证失败保持对应 HTTP 状态码。
     *
     * @param e 带状态码的认证业务异常，其消息已确保可对外展示
     * @return 以异常自带状态码返回的响应
     */
    @ExceptionHandler(AuthFailure.class)
    public ResponseEntity<Map<String, String>> auth(AuthFailure e) {
        return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
    }
}
