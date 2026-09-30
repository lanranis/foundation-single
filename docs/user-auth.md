# 用户与登录

用户领域使用 usr 表前缀，三表结构和初始化字典集中维护在 docs/database/schema.sql：
tusr_user、tusr_password_identity、tusr_wechat_identity。字典 user_status 包含 active、disabled、cancelled；
wechat_channel 包含 mini_program、website。外键同时约束字典类型和编码，应用检查字典是否启用。
已有远端字典使用 is_enabled，读取层兼容旧字段；新库使用 enabled。

## 启动与接口

启用 supabase profile 使用现有数据库配置。公开 DTO 放在 user.api.dto，使用普通 Java 类、
Bean Validation 注解和 Javadoc；领域不可变快照及内部状态可以使用 record。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | /api/auth/register | 注册账号，返回 201 |
| POST | /api/auth/login | 账号密码登录 |
| POST | /api/auth/wechat/mini-program | 小程序 code 登录 |
| POST | /api/auth/wechat/mini-program/bind | 登录后绑定小程序微信 |
| GET | /api/auth/wechat/website/authorize | 获取扫码授权地址与 Session Cookie |
| POST | /api/auth/wechat/website/bind/authorize | 登录后获取微信绑定授权地址 |
| GET | /api/auth/wechat/website/callback | code、state 回调，返回登录 JSON |
| GET | /api/auth/me | 当前用户资料 |
| PUT | /api/auth/me/login-name | 当前用户设置或修改唯一登录名 |
| POST | /api/auth/logout | 撤销当前凭证，返回 204 |

注册和密码登录请求：

```json
{"loginName": "alice", "password": "example-password"}
```

账号为 3～64 位英文、数字或下划线，不区分大小写；密码至少 8 个字符，UTF-8 长度不超过
72 字节。密码保存为含算法标识的 BCrypt 哈希。连续五次密码错误锁定十五分钟。
注册只创建身份，随后调用登录接口；登录返回 accessToken、tokenType、expiresAt、user。
受保护接口使用 `Authorization: Bearer <accessToken>`。user 仅包含 loginName、nickname、avatarUrl、status，不返回内部自增 ID。
错误统一返回 message，不回显原始密码或数据库异常。

用户、密码身份和微信身份均使用 bigint 自增主键，Java 使用 Long；ID 无业务含义且不对外暴露。
登录名存于用户主体，允许微信首次登录时为 null。它是可修改的唯一登录标识，不是永久编号；
内部关联与会话始终使用不变的用户 ID，改名不会产生新用户或使当前会话失效。
使用当前 Bearer 凭证向 `PUT /api/auth/me/login-name` 提交 `{"loginName":"new_name"}` 可填写或修改；
不区分大小写的全局唯一约束同时覆盖微信用户和密码用户，重复返回 409。
修改后密码用户使用新登录名登录，旧登录名立即失效并可被其他用户使用，不支持旧名别名。
微信用户填写登录名不等于设置密码，仍通过微信登录；后续密码设置能力另行实现。

## 微信配置与联调

在 application-wechat-example.yaml 填入各应用的 AppID、AppSecret、开放平台标识及网站回调
URI，启用 `supabase,wechat-example` 两个 profile。platform-key 是本项目定义的开放平台账号
标识；小程序和网站应属于同一开放平台。当前没有真实微信配置，因此微信真实授权联调尚未完成。

小程序先调用 wx.login，将返回的 code 提交为 `{"code":"临时凭证"}`；后端调用微信
code2Session 验证，不能由客户端直接提交 openid 或 unionid 作为认证依据。

网站获取 authorizationUrl 后在同一浏览器访问该地址，必须保留 Session Cookie。
微信网站应用后台配置的回调指向 /api/auth/wechat/website/callback。
state 五分钟有效且只使用一次；初版回调返回 JSON，前端登录页面需进一步接入。
绑定入口必须先携带本系统 Bearer 凭证，回调沿用授权时绑定的用户。

按 AppID/OpenID 查询身份；缺少具体身份且有 UnionID 时，在相同开放平台下关联已有用户。
无 UnionID 时创建独立身份，不能通过头像或昵称合并账号。绑定冲突返回 409，涉及两个既有
用户的冲突需人工确认，不提供自动合并接口。只有微信登录的用户后续设置密码功能尚未提供。

## 单机初版边界

访问凭证为随机 256 位 opaque Token，内存保存，两个小时失效，退出后立即撤销。
应用重启会清空全部会话，不支持多实例共享。用户被停用或对应状态字典停用后，已有凭证
也无法继续访问。认证接口按来源地址限制每分钟 30 次，反向代理部署前需按实际代理规则调整。
当前未提供密码找回、改密、解绑、管理员权限或持久会话功能。

Spring Security 与 Validation 均由 Spring Boot BOM 管理；Spring Security 使用 Apache-2.0，
Validation 使用 Boot 官方 starter（Hibernate Validator 实现）。不引入 ORM 或 Supabase Auth。
密码编码替代方案是自建密码库，但当前选择框架维护的编码器。

## 验证

默认 `./gradlew clean build` 执行离线业务、HTTP 校验、会话、鉴权与 state 重放测试。
真实数据库验证：

```sh
./gradlew test --tests '*UserDatabaseTests' --tests '*SupabaseConnectionTests' -Dsupabase.integration=true
```

UserDatabaseTests 的数据在测试事务结束后回滚，不保留测试用户。
HTTP 微信流程使用替身验证回调和身份绑定，不代表真实微信凭据已通过。

远端三张用户表已启用 RLS 并撤销 anon/authenticated 权限，只通过 Java 后端访问；
Supabase 提示 RLS 未配置策略属于本次后端专用访问设计。

数据库密码通过环境变量 `SUPABASE_DB_PASSWORD` 提供，禁止将真实密码写入配置或提交到仓库。
