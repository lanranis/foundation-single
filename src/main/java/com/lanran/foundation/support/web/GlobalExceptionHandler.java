package com.lanran.foundation.support.web;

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
import java.util.stream.Collectors;

/**
 * 全局通用异常映射，对所有控制器生效。
 *
 * <p>只处理与业务语义无关的框架级异常。带业务语义的异常必须由所属业务域自行声明
 * {@code @RestControllerAdvice}，因为 {@code support} 不得依赖具体业务包，
 * 否则依赖方向会变成 {@code support -> business}，破坏包边界。
 *
 * <p>统一响应体为 {@code {"message": "..."}}，不回显客户端提交的原始取值、
 * SQL 报文或异常堆栈。
 *
 * <p>业务域若需要为某个异常提供带业务措辞的映射，可在自己的 {@code @RestControllerAdvice}
 * 上声明更高优先级（例如 {@code @Order(0)}）：Spring 按 advice 顺序取第一个能匹配的处理方法，
 * 因此业务域可以覆盖本类的通用映射。
 *
 * <p>本类刻意不提供 {@code Exception} 兜底处理：兜底会把 Spring MVC 自身的
 * {@code ResponseStatusException}（例如 404、405）一并压成 500，破坏框架既有语义。
 * 确需兜底时应改为继承 {@code ResponseEntityExceptionHandler} 并单独评估响应体格式。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 由 Spring 容器实例化；本类只做异常映射，不持有任何状态或依赖。 */
    public GlobalExceptionHandler() {}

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
                        .collect(Collectors.joining("; "));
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
     * 唯一约束冲突统一返回 409。
     *
     * <p>{@link DuplicateKeyException} 是 {@link DataAccessException} 的子类，
     * Spring 在同一 advice 内选择最具体的处理器，因此本方法优先于 {@link #database} 命中。
     *
     * <p>不向客户端区分具体是哪一列冲突，避免泄露账号是否已存在。
     *
     * @param e 数据库唯一约束冲突异常
     * @return 409 响应，体为固定提示文案
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Map<String, String>> duplicate(DuplicateKeyException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", "数据已存在，请确认唯一约束冲突的字段"));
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
