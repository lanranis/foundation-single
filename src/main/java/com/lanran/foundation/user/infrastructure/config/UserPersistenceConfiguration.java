package com.lanran.foundation.user.infrastructure.config;

import com.lanran.foundation.user.infrastructure.persistence.mapper.UserMapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** 仅在启用数据库能力时注册用户 Mapper。 */
@Configuration(proxyBeanMethods = false)
@Profile("supabase")
@MapperScan(basePackageClasses = UserMapper.class)
public class UserPersistenceConfiguration {

    /** 由 Spring 容器实例化；本类只承载 Mapper 扫描注解，不包含任何逻辑。 */
    public UserPersistenceConfiguration() {}
}
