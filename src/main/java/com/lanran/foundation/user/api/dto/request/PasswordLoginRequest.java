package com.lanran.foundation.user.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 账号密码注册与登录请求。 */
public class PasswordLoginRequest {

    /** 登录账号，3～64 位英文、数字或下划线。 */
    @NotBlank(message = "账号不能为空")
    @Pattern(regexp = "[A-Za-z0-9_]{3,64}", message = "账号需为 3～64 位英文、数字或下划线")
    private String loginName;

    /** 原始密码，仅用于当前请求，不得记录到日志。 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 8, max = 72, message = "密码长度需为 8～72 个字符")
    private String password;

    /** 用于请求 JSON 反序列化。 */
    public PasswordLoginRequest() {
    }

    /** 返回登录账号，3～64 位英文、数字或下划线。 */
    public String getLoginName() {
        return loginName;
    }

    /** 设置登录账号，3～64 位英文、数字或下划线。 */
    public void setLoginName(String loginName) {
        this.loginName = loginName;
    }

    /** 返回原始密码，仅用于当前请求，不得记录到日志。 */
    public String getPassword() {
        return password;
    }

    /** 设置原始密码，仅用于当前请求，不得记录到日志。 */
    public void setPassword(String password) {
        this.password = password;
    }
}
