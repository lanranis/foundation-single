package com.lanran.foundation.user.application;

import org.springframework.http.HttpStatus;

/** 带 HTTP 状态码的认证业务异常，消息仅包含可对外展示的信息。 */
public final class AuthFailure extends RuntimeException {

    /** 对外返回的 HTTP 状态码。 */
    private final HttpStatus status;

    /**
     * 创建认证业务异常。
     *
     * @param status 对外返回的 HTTP 状态码
     * @param message 可安全展示给客户端的提示，不得包含密码、令牌或数据库细节
     */
    public AuthFailure(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    /**
     * 返回对外响应的 HTTP 状态码。
     *
     * @return HTTP 状态码
     */
    public HttpStatus status() {
        return status;
    }
}
