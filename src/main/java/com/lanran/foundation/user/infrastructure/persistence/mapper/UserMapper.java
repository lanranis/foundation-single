package com.lanran.foundation.user.infrastructure.persistence.mapper;

import com.lanran.foundation.user.infrastructure.persistence.entity.UserEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 用户资料查询、创建及原子更新映射。 */
public interface UserMapper extends BaseMapper<UserEntity> {

    /** 创建用户并返回数据库生成的主键。 */
    @Select(value = "insert into public.tusr_user(nickname) values(#{nickname}) returning id", affectData = true)
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    Long create(@Param("nickname") String nickname);

    /** 查询登录名归属。 */
    @Select("select id from public.tusr_user where normalized_login_name=#{normalized}")
    Long loginNameOwner(@Param("normalized") String normalized);

    /** 更新登录名并推进版本号。 */
    @Update("""
            update public.tusr_user set
            login_name=#{login},normalized_login_name=#{normalized},updated_at=now(),version=version+1
            where id=#{userId}
            """)
    void loginName(@Param("userId") Long userId, @Param("login") String login, @Param("normalized") String normalized);

    /** 记录成功登录。 */
    @Update("update public.tusr_user set last_login_at=now(),updated_at=now(),version=version+1 where id=#{userId}")
    void success(@Param("userId") Long userId);

    /** 绑定微信统一身份。 */
    @Update("""
            update public.tusr_user set
            wechat_platform_key=#{platform},wechat_unionid=#{unionid},updated_at=now(),version=version+1
            where id=#{userId}
            """)
    void bindUnion(@Param("userId") Long userId, @Param("platform") String platform, @Param("unionid") String unionid);
}
