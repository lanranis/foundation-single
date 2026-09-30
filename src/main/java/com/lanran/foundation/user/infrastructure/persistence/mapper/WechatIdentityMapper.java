package com.lanran.foundation.user.infrastructure.persistence.mapper;

import com.lanran.foundation.user.infrastructure.persistence.entity.WechatIdentityEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/** 微信应用身份的查询和登录记录映射。 */
public interface WechatIdentityMapper extends BaseMapper<WechatIdentityEntity> {

    /** 新增微信应用身份。 */
    @Insert("""
            insert into public.tusr_wechat_identity(user_id,channel,app_id,openid,last_login_at)
            values(#{userId},#{channel},#{appId},#{openid},now())
            """)
    void insertWechat(@Param("userId") Long userId, @Param("channel") String channel, @Param("appId") String appId, @Param("openid") String openid);

    /** 更新微信身份登录时间。 */
    @Update("""
            update public.tusr_wechat_identity set last_login_at=now(),updated_at=now() where
            app_id=#{appId} and openid=#{openid}
            """)
    void wechatSuccess(@Param("appId") String appId, @Param("openid") String openid);
}
