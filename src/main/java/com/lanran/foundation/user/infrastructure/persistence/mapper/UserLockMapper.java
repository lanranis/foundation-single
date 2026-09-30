package com.lanran.foundation.user.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 用户认证所需的 PostgreSQL 事务级协调锁映射。 */
public interface UserLockMapper {

    /** 获取事务级协调锁，必须在事务内调用。 */
    @Select("select 1 from pg_advisory_xact_lock(hashtext(#{key}))")
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    Integer lock(@Param("key") String key);
}
