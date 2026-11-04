package com.lanran.foundation.user.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 当前用户设置或修改登录名的请求；不允许指定其他用户。 */
public class LoginNameRequest {

    /** 全局唯一、不区分大小写的登录名。 */
    @NotBlank
    @Pattern(regexp = "[A-Za-z0-9_]{3,64}", message = "需为 3～64 位英文、数字或下划线")
    private String loginName;

    /** 用于请求 JSON 反序列化。 */
    public LoginNameRequest() {
    }

    /**
     * 返回待设置的登录名。
     *
     * @return 客户端提交的目标登录名，保留原始大小写
     */
    public String getLoginName() {
        return loginName;
    }

    /**
     * 设置待修改的登录名。
     *
     * @param loginName 待设置的登录名，由 JSON 反序列化写入
     */
    public void setLoginName(String loginName) {
        this.loginName = loginName;
    }
}
