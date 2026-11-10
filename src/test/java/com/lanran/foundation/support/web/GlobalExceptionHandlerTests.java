package com.lanran.foundation.support.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 验证通用异常映射对任意控制器全局生效。
 *
 * <p>测试刻意使用与业务无关的探针控制器：改动前这些异常只在 user 域的 AuthController 上被处理，
 * 换任何其他控制器都会漏出框架默认错误页。这里能返回统一 JSON，即证明处理范围已经全局化。
 *
 * <p>使用 standaloneSetup 而非完整 Spring 上下文，不依赖数据库，也不需要 Boot 测试自动配置。
 */
class GlobalExceptionHandlerTests {

    private MockMvc mockMvc;

    /** 探针请求体，用于触发字段级校验失败。 */
    public record Payload(
            @NotBlank(message = "名称不能为空")
                    @Size(min = 8, message = "名称至少 8 个字符")
                    String name) {}

    /** 探针控制器，逐个入口触发一类框架级异常。 */
    @RestController
    static class ProbeController {

        /** 触发请求体校验失败。 */
        @PostMapping("/probe/echo")
        public String echo(@Valid @RequestBody Payload payload) {
            return payload.name();
        }

        /** 触发唯一约束冲突，异常消息中带有不应外泄的约束名。 */
        @GetMapping("/probe/duplicate")
        public String duplicate() {
            throw new DuplicateKeyException(
                    "duplicate key value violates unique constraint tusr_user_login_name_key");
        }

        /** 触发数据库故障，异常消息中带有不应外泄的连接信息。 */
        @GetMapping("/probe/database")
        public String database() {
            throw new QueryTimeoutException("connection to 10.0.0.1:5432 refused");
        }

        /** 触发未被通用映射覆盖的异常。 */
        @GetMapping("/probe/unhandled")
        public String unhandled() {
            throw new IllegalStateException("internal detail");
        }
    }

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.standaloneSetup(new ProbeController())
                        .setControllerAdvice(new GlobalExceptionHandler())
                        .build();
    }

    @Test
    void validationFailureReturns400AndHidesSubmittedValue() throws Exception {
        mockMvc.perform(
                        post("/probe/echo")
                                .contentType("application/json")
                                .content("{\"name\":\"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("name")))
                // 只回显字段名与校验提示，不回显客户端提交的原始取值。
                .andExpect(content().string(not(containsString("abc"))));
    }

    @Test
    void malformedJsonReturns400WithFixedMessage() throws Exception {
        mockMvc.perform(
                        post("/probe/echo").contentType("application/json").content("{\"name\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("请求参数格式无效"));
    }

    @Test
    void duplicateKeyReturns409AndHidesConstraintName() throws Exception {
        mockMvc.perform(get("/probe/duplicate"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").exists())
                .andExpect(content().string(not(containsString("tusr_user_login_name_key"))));
    }

    @Test
    void dataAccessFailureReturns503AndHidesConnectionDetail() throws Exception {
        mockMvc.perform(get("/probe/database"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("数据库暂不可用或结构尚未初始化"))
                .andExpect(content().string(not(containsString("10.0.0.1"))));
    }

    /** 锁定设计决定：不设 Exception 兜底，避免把 404、405 等框架语义压成 500。 */
    @Test
    void unhandledExceptionIsNotSwallowedByCatchAll() {
        assertThrows(Exception.class, () -> mockMvc.perform(get("/probe/unhandled")));
    }
}
