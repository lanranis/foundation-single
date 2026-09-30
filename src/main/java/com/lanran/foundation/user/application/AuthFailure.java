package com.lanran.foundation.user.application;

import org.springframework.http.HttpStatus;

/** 带 HTTP 状态码的认证业务异常，消息仅包含可对外展示的信息。 */
public final class AuthFailure extends RuntimeException {
    private final HttpStatus status;

    public AuthFailure(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
