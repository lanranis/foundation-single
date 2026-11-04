package com.lanran.foundation.user.api;

import com.lanran.foundation.user.application.AuthFailure;

import jakarta.validation.ConstraintViolationException;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/** 认证接口异常映射，响应中不暴露数据库报文或原始密码。 */
@RestControllerAdvice(assignableTypes = AuthController.class)
public class AuthErrors {

    /** 由 Spring 容器实例化；本类只做异常映射，不持有任何状态或依赖。 */
    public AuthErrors() {}

    /**
     * 参数校验失败，不回显被拒绝的请求字段值。
     *
     * <p>只拼接字段名与校验提示，不包含客户端提交的原始取值，
     * 避免密码等敏感入参通过错误响应被回显。
     *
     * @param e 请求体校验异常
     * @return 400 响应，体为 {@code {"message": "..."}}
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> validation(MethodArgumentNotValidException e) {
        String message =
                e.getBindingResult().getFieldErrors().stream()
                        .map(error -> error.getField() + ": " + error.getDefaultMessage())
                        .collect(java.util.stream.Collectors.joining("; "));
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }

    /**
     * 拒绝无法解析的 JSON 或无效的 URL 参数。
     *
     * <p>不向客户端返回解析器原始报文，因为其中可能包含请求体片段或内部类名。
     *
     * @param e JSON 解析异常或方法参数约束异常
     * @return 400 响应，体为固定提示文案
     */
    @ExceptionHandler({HttpMessageNotReadableException.class, ConstraintViolationException.class})
    public ResponseEntity<Map<String, String>> invalidRequest(Exception e) {
        return ResponseEntity.badRequest().body(Map.of("message", "请求参数格式无效"));
    }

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

    /**
     * 唯一约束冲突统一返回 409。
     *
     * <p>不向客户端区分“登录名重复”与“微信身份重复”，避免泄露账号是否存在。
     *
     * @param e 数据库唯一约束冲突异常
     * @return 409 响应，体为固定提示文案
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Map<String, String>> duplicate(DuplicateKeyException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", "账号或微信身份已存在，请确认绑定关系"));
    }

    /**
     * 数据库故障返回 503，隐藏内部 SQL 和连接信息。
     *
     * @param e 数据访问异常
     * @return 503 响应，体为固定提示文案
     */
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> database(DataAccessException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("message", "数据库暂不可用或结构尚未初始化"));
    }
}
