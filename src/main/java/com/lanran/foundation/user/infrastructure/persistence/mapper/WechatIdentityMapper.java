package com.lanran.foundation.user.infrastructure.persistence.mapper;

import com.lanran.foundation.user.infrastructure.persistence.entity.WechatIdentityEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/** 微信应用身份的查询和登录记录映射。 */
public interface WechatIdentityMapper extends BaseMapper<WechatIdentityEntity> {

    /**
     * 新增微信应用身份。
     *
     * <p>{@code channel_type} 不在列清单中，直接使用数据库默认值，避免应用与 schema 重复定义。
     * 插入时即写入 {@code last_login_at}，因为本方法只在登录或绑定成功后调用，
     * 首次绑定本身就构成一次成功登录。
     *
     * @param userId 归属的内部用户主键
     * @param channel 登录渠道编码，对应 wechat_channel 字典
     * @param appId 微信应用标识
     * @param openid 应用内微信用户标识
     */
    @Insert("""
            insert into public.tusr_wechat_identity(user_id,channel,app_id,openid,last_login_at)
            values(#{userId},#{channel},#{appId},#{openid},now())
            """)
    void insertWechat(@Param("userId") Long userId, @Param("channel") String channel, @Param("appId") String appId, @Param("openid") String openid);

    /**
     * 更新微信身份登录时间。
     *
     * <p>按 AppID + OpenID 定位而不按主键，因为调用方持有的是微信返回的身份而非内部主键；
     * 该组合在表上有唯一约束，定位结果唯一。
     *
     * @param appId 微信应用标识
     * @param openid 应用内微信用户标识
     */
    @Update("""
            update public.tusr_wechat_identity set last_login_at=now(),updated_at=now() where
            app_id=#{appId} and openid=#{openid}
            """)
    void wechatSuccess(@Param("appId") String appId, @Param("openid") String openid);
}
