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

    /** 锁定并读取密码身份。 */
    @Select("""
            select p.* from public.tusr_password_identity p join public.tusr_user u on
            u.id=p.user_id where u.normalized_login_name=#{normalized} for update of p
            """)
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    PasswordIdentityEntity password(@Param("normalized") String normalized);

    /** 更新失败次数并允许清空锁定时间。 */
    @Update("""
            update public.tusr_password_identity set
            failed_attempts=#{failures},locked_until=#{until,jdbcType=TIMESTAMP},updated_at=now()
            where user_id=#{userId}
            """)
    void failed(@Param("userId") Long userId, @Param("failures") int failures, @Param("until") Instant until);
}
