package com.lanran.foundation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Foundation 应用入口。
 *
 * <p>根包只保留应用入口和极少量全局声明，以保证 Spring Boot 默认组件扫描能覆盖所有下级包；
 * 工具类和业务类不得直接放在本包。
 *
 * <p>默认 profile 排除了数据源自动配置，未启用 {@code supabase} 时无需数据库即可启动。
 */
@SpringBootApplication
public class FoundationApplication {

    /** 由 Spring Boot 实例化；本类所在的根包位置决定了默认组件扫描范围。 */
    public FoundationApplication() {}

    /**
     * 启动 Spring Boot 应用。
     *
     * @param args 命令行参数，可用于覆盖配置项或指定激活的 profile
     */
    public static void main(String[] args) {
        SpringApplication.run(FoundationApplication.class, args);
    }
}
