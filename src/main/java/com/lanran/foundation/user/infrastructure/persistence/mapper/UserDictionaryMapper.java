package com.lanran.foundation.user.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 用户认证依赖的字典有效性查询。 */
public interface UserDictionaryMapper {

    /** 检查启用字典项并兼容旧版字段。 */
    @Select("""
            select exists(select 1 from public.tcomm_dict d where dict_type=#{type} and
            dict_code=#{code} and
            coalesce((to_jsonb(d)->>'enabled')::boolean,(to_jsonb(d)->>'is_enabled')::boolean,false))
            """)
    boolean enabled(@Param("type") String type, @Param("code") String code);
}
