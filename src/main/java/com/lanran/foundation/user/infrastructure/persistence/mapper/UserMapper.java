package com.lanran.foundation.user.infrastructure.persistence.mapper;

import com.lanran.foundation.user.infrastructure.persistence.entity.UserEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 用户资料查询、创建及原子更新映射。 */
public interface UserMapper extends BaseMapper<UserEntity> {

    /**
     * 创建用户并返回数据库生成的主键。
     *
     * <p>主键由数据库 {@code generated always as identity} 生成，因此用
     * {@code insert ... returning id} 一次取回。该语句本质是写入操作，必须标注
     * {@code affectData = true} 让 MyBatis 按更新语义处理，否则会被当成普通查询而进入缓存。
     *
     * <p>只写入 nickname，状态、状态字典类型、时间戳和版本号全部依赖数据库默认值，
     * 避免应用侧重复定义默认值而与 schema 不一致。
     *
     * @param nickname 用户昵称；微信自动建号时传 null，登录名事后由用户自行设置
     * @return 数据库生成的用户主键
     */
    @Select(value = "insert into public.tusr_user(nickname) values(#{nickname}) returning id", affectData = true)
    // 强制刷新并禁用缓存，保证 returning 的主键来自本次写入而非缓存结果。
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    Long create(@Param("nickname") String nickname);

    /**
     * 查询登录名归属。
     *
     * @param normalized 规范化后的登录名
     * @return 占用该登录名的用户主键，未被占用时返回 null
     */
    @Select("select id from public.tusr_user where normalized_login_name=#{normalized}")
    Long loginNameOwner(@Param("normalized") String normalized);

    /**
     * 更新登录名并推进版本号。
     *
     * <p>同时写入原始登录名与规范化登录名，全局唯一约束建在后者上，
     * 以实现不区分大小写的唯一性，同时保留用户输入的原大小写用于展示。
     *
     * <p>{@code version=version+1} 在 SQL 内原子递增，仅作变更计数；
     * 当前未启用乐观锁插件也不做版本比对，因此不能依赖它检测并发冲突。
     *
     * @param userId 内部用户主键
     * @param login 保留原始大小写的登录名
     * @param normalized 规范化后用于唯一性比较的登录名
     */
    @Update("""
            update public.tusr_user set
            login_name=#{login},normalized_login_name=#{normalized},updated_at=now(),version=version+1
            where id=#{userId}
            """)
    void loginName(@Param("userId") Long userId, @Param("login") String login, @Param("normalized") String normalized);

    /**
     * 记录成功登录。
     *
     * <p>登录时间使用数据库 {@code now()} 而非应用传入的时间，
     * 以数据库时钟为单一时间源，避免多节点时钟偏移影响记录准确性。
     *
     * @param userId 内部用户主键
     */
    @Update("update public.tusr_user set last_login_at=now(),updated_at=now(),version=version+1 where id=#{userId}")
    void success(@Param("userId") Long userId);

    /**
     * 绑定微信统一身份。
     *
     * <p>开放平台标识与 UnionID 存在用户主体表而不是身份表，
     * 因为一个用户只归属一个开放平台，放在主体上才能直接约束跨应用关联。
     *
     * @param userId 内部用户主键
     * @param platform 开放平台账号标识
     * @param unionid 开放平台内跨应用统一标识
     */
    @Update("""
            update public.tusr_user set
            wechat_platform_key=#{platform},wechat_unionid=#{unionid},updated_at=now(),version=version+1
            where id=#{userId}
            """)
    void bindUnion(@Param("userId") Long userId, @Param("platform") String platform, @Param("unionid") String unionid);
}
