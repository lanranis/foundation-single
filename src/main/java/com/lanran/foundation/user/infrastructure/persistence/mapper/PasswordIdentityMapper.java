package com.lanran.foundation.user.infrastructure.persistence.mapper;

import com.lanran.foundation.user.infrastructure.persistence.entity.PasswordIdentityEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import java.time.Instant;

/** 密码身份的插入、锁定查询及失败计数映射。 */
public interface PasswordIdentityMapper extends BaseMapper<PasswordIdentityEntity> {

    /**
     * 锁定并读取密码身份。
     *
     * <p>登录名保存在用户主体表，因此需联表定位对应的身份行。
     * {@code for update of p} 只锁定身份表行而不锁用户表行，
     * 避免登录失败计数更新阻塞同一用户的资料修改。
     *
     * <p>必须在事务内调用，行锁才能持续到失败计数写入完成。
     *
     * @param normalized 规范化后的登录名
     * @return 密码身份实体；账号不存在或尚无密码身份时返回 null
     */
    @Select("""
            select p.* from public.tusr_password_identity p join public.tusr_user u on
            u.id=p.user_id where u.normalized_login_name=#{normalized} for update of p
            """)
    // 关闭语句缓存：必须读到最新的失败计数，
    // 复用一级缓存会拿到旧值，导致计数累加错误、锁定无法触发。
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    PasswordIdentityEntity password(@Param("normalized") String normalized);

    /**
     * 更新失败次数并允许清空锁定时间。
     *
     * @param userId 内部用户主键
     * @param failures 待写入的连续失败次数，传 0 表示重置
     * @param until 锁定截止时间；显式声明 {@code jdbcType=TIMESTAMP} 是为了能绑定 null
     *     以解除锁定，否则 MyBatis 无法推断空值的数据库类型而报错
     */
    @Update("""
            update public.tusr_password_identity set
            failed_attempts=#{failures},locked_until=#{until,jdbcType=TIMESTAMP},updated_at=now()
            where user_id=#{userId}
            """)
    void failed(@Param("userId") Long userId, @Param("failures") int failures, @Param("until") Instant until);
}
