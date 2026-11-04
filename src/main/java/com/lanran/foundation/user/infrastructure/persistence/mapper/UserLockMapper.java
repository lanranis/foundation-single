package com.lanran.foundation.user.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 用户认证所需的 PostgreSQL 事务级协调锁映射。 */
public interface UserLockMapper {

    /**
     * 获取事务级协调锁，必须在事务内调用。
     *
     * <p>{@code hashtext} 把任意业务文本键映射为整型锁标识，调用方可直接使用
     * {@code password:alice} 这类可读键，无需自行维护键到整数的分配。
     * 不同文本键存在哈希碰撞的理论可能，碰撞只会造成不必要的串行化，不影响正确性。
     *
     * <p>锁在事务提交或回滚时由 PostgreSQL 自动释放；脱离事务调用会立即释放，起不到串行化作用。
     *
     * @param key 业务锁键
     * @return 固定为 1，仅为满足查询映射，调用方忽略即可
     */
    @Select("select 1 from pg_advisory_xact_lock(hashtext(#{key}))")
    // 关闭语句缓存并强制刷新：锁请求必须每次都真正抵达数据库，
    // 若复用 MyBatis 一级缓存，同一事务内的重复调用会直接返回旧结果，锁形同虚设。
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    Integer lock(@Param("key") String key);
}
