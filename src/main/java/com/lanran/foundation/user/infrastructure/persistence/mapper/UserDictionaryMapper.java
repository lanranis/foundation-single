package com.lanran.foundation.user.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 用户认证依赖的字典有效性查询。 */
public interface UserDictionaryMapper {

    /**
     * 检查启用字典项并兼容旧版字段。
     *
     * <p>通过 {@code to_jsonb(d)->>'enabled'} 间接取值：列不存在时返回 NULL，而不是在语句解析
     * 阶段直接报错，因此同一条 SQL 既能运行在使用 {@code enabled} 的新库，也能运行在仍使用
     * {@code is_enabled} 的旧库；若直接写 {@code d.enabled}，在旧库会因列不存在而执行失败。
     *
     * <p>{@code coalesce} 的兜底值为 false：两个字段都缺失时判定为未启用，
     * 采取保守策略阻止登录而不是默认放行。
     *
     * @param type 字典类型，例如 user_status
     * @param code 字典编码，例如 active
     * @return 字典项存在且处于启用状态时返回 true
     */
    @Select("""
            select exists(select 1 from public.tcomm_dict d where dict_type=#{type} and
            dict_code=#{code} and
            coalesce((to_jsonb(d)->>'enabled')::boolean,(to_jsonb(d)->>'is_enabled')::boolean,false))
            """)
    boolean enabled(@Param("type") String type, @Param("code") String code);
}
