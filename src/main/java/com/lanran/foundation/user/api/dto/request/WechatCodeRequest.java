package com.lanran.foundation.user.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 微信临时登录凭证请求。 */
public class WechatCodeRequest {

    /** 客户端获取的临时 code，由服务端向微信验证。 */
    @NotBlank(message = "微信 code 不能为空")
    @Size(max = 512, message = "微信 code 长度超限")
    private String code;

    /** 用于请求 JSON 反序列化。 */
    public WechatCodeRequest() {
    }

    /**
     * 返回客户端获取的临时 code，由服务端向微信验证。
     *
     * @return 微信临时登录凭证
     */
    public String getCode() {
        return code;
    }

    /**
     * 设置客户端获取的临时 code，由服务端向微信验证。
     *
     * @param code 待设置的微信临时凭证，由 JSON 反序列化写入
     */
    public void setCode(String code) {
        this.code = code;
    }
}
