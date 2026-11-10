# 数据库维护规则

本文档集中说明 Foundation 的数据库连接、对象命名、结构维护、初始化数据和权限边界。数据库相关规则优先在本文档增加对应章节，不为单条规则单独创建文档。可执行的完整数据库初始化内容统一保存在 [schema.sql](schema.sql)。

## 数据库基线

- 数据库服务：Supabase。
- 数据库引擎：PostgreSQL。
- 应用连接：Spring JDBC、HikariCP 和 PostgreSQL JDBC Driver。
- 启用方式：Spring `supabase` profile。
- 当前工程只提供数据库连接和基础结构，不包含 ORM、Supabase Auth 或 Data API 客户端。

## 连接配置

数据库配置位于 `src/main/resources/application-supabase.yaml`。当前已填写 Foundation 项目的 Session Pooler 地址和用户名，将 `password` 替换为 Supabase 数据库密码后即可使用。数据库密码不是 Supabase API key。

启动应用：

```sh
./gradlew bootRun --args='--spring.profiles.active=supabase'
```

IDE 中可将 Active profiles 设置为 `supabase`。复制项目模板时，需要替换数据库地址、用户名和密码。Session Pooler 使用 5432 端口；连接池最大连接数默认为 5，可通过 `DB_POOL_MAX_SIZE` 覆盖。

示例 URL 使用 `sslmode=require`，保证传输加密，但不完成服务器身份校验。需要完整身份校验时，应使用 `sslmode=verify-full` 并配置可信根证书 `sslrootcert`。

真实连接验证：

```sh
./gradlew test --tests '*SupabaseConnectionTests' -Dsupabase.integration=true
```

该测试通过应用数据源执行 `SELECT 1`，不修改结构或业务数据。普通构建不会访问云数据库；显式启用验证但连接失败时，测试必须失败。

## 表命名规则

业务表统一使用以下格式：

```text
t<domain>_<entity>[_<qualifier>...]
```

- `t` 是固定前缀，表示该对象是一张业务表。
- `<domain>` 是紧跟 `t` 的领域标识。
- `<entity>` 表示表承载的核心实体或概念。
- `<qualifier>` 只在核心实体不足以准确表达含义时增加。
- 表名统一使用小写英文和下划线，优先使用单数名词；不使用中文、拼音、大小写混合、连续下划线或数据库保留字。

表名优先控制在 4 个英文语义单词以内，固定前缀 `t` 不计入单词数量，领域标识按一个语义单词计算。不得为了限制数量而使用难以理解的缩写、删除关键含义或制造歧义；无法准确压缩时允许放宽，以含义准确和可读为先。仍应删除 `data`、`info`、`record` 等没有区分度的冗余词。PostgreSQL 标识符不得超过 63 字节。

领域标识必须先在本文档登记。同一领域只能保留一个标识，不得混用近义词。

| 领域标识 | 含义 | 使用范围 |
| --- | --- | --- |
| `comm` | 平台公共约定 | 不归属于具体业务领域、由整个平台共同使用的基础约定 |
| `usr` | 用户与认证 | 用户主体、密码身份、微信应用身份 |

`comm` 不能因为某张表被多处调用而使用。属于订单、用户、库存等具体业务领域的表应使用对应领域标识，并在确定领域时登记。

平台公共字典表为 `tcomm_dict`：`t` 表示业务表，`comm` 表示平台公共领域，`dict` 表示字典实体。

新增表前应检查：名称是否准确表达领域和实体、领域标识是否已经登记、是否存在含义相同但命名不同的表、缩写是否具有统一约定。超过 4 个语义单词时，应在表设计说明中记录不能继续压缩的原因。

## 数据库结构与初始化数据

所有数据库结构和必要初始化数据集中维护在 [schema.sql](schema.sql)：

- 表、约束、索引、字段注释和 RLS 设置放在“数据库结构”区域。
- 应用正常运行必需且已经确认的数据放在“初始化数据”区域。
- 相同类型的内容通过注释分区并写明用途，不按表拆分文件。
- SQL 必须能够在空数据库中按顺序执行。
- 修改远端数据库前先更新 `schema.sql`，实际执行内容必须与文档一致，禁止只在 Supabase 控制台修改。
- 已有数据库的结构变更应保留迁移记录；`schema.sql` 始终反映新数据库的最终初始化状态，不堆叠已经废弃的试验结构。
- 可重复执行的初始化数据应使用唯一约束配合 `insert ... on conflict`，明确重复执行时的行为。
- 未经确认不得自行添加示例业务数据。

## 表结构通用要求

- 每张表必须有明确主键。
- 普通业务表、用户表和身份表统一使用 `id bigint generated always as identity primary key`；ID 无业务含义、不可修改，不以登录名或微信标识代替主键。Java 使用 `Long`，外键使用 `bigint`。自增 ID 不保证连续，不用于表示记录数量。
- 用户 ID 仅在后端持久化、身份关联和会话中使用，不在公开 DTO 中返回。公开用户资料使用 `loginName`，该字段可修改且允许为空，不是永久身份编号，不能用于外键、授权依据或会话定位。
- 登录名保存在用户主体表，规范化后全局唯一、不区分大小写；微信首次登录无需填写。数据库允许多个 NULL，但不接受空串；设置和修改通过当前用户的已认证会话完成，不接受客户端提交内部 ID。
- 必填文本字段应同时设置 `not null` 和非空白检查，避免只包含空格。
- 唯一性属于业务规则时，应使用数据库唯一约束保证。
- 索引应对应实际查询条件，不为每个字段机械创建索引。
- 字段应写数据库注释，说明业务含义、取值范围或维护方。
- 单独日期使用 PostgreSQL `date` 类型，包含时间的字段使用 `timestamptz` 类型。
- 接口 JSON 输出统一为 ISO-8601：`date` 输出 `2026-11-04`，`timestamptz` 输出 `2026-11-04T06:14:29.302Z`。这是 Jackson 3 的默认行为，不需要额外配置，也不要用配置去强制覆盖使用方的显式意图。
- 展示格式不由后端决定。后端不知道用户的时区与语言，返回 `yyyy年MM月dd日` 这类成品字符串会让前端无法排序、无法换算时区、无法切换语言、也无法计算“3 分钟前”这类相对时间，原始时间点信息已经丢失。页面展示由前端用 `Intl.DateTimeFormat`（浏览器原生、零依赖）或 `dayjs` 本地化；不引入 Moment.js，该项目已进入维护模式。
- 后端只在直接生成给人看的最终文本时才自行格式化，例如导出文件、报表、通知文案、文件名与批次号，使用 `toolkit.time` 的 `CommonTimeFormat` 与 `DateTimes`；判断依据是输出物不再有前端接手。
- `created_at` 和 `updated_at` 统一使用 `timestamptz`，默认使用数据库当前时间；数据库中保存时间值，不保存格式化后的字符串。
- 布尔字段使用 PostgreSQL `boolean` 类型，命名使用 `enabled`、`deleted`、`visible` 等状态词，不以 `is_` 开头，以便 Java 生成自然的 `getEnabled/setEnabled` 方法。
- 不统一使用字符 `0/1` 表示布尔状态；只有兼容旧系统时才使用 `smallint`，并增加 `check (<field> in (0, 1))` 约束。

## Supabase 权限规则

- `public` schema 中的业务表必须启用 RLS。
- 新表默认不向 `anon` 或 `authenticated` 添加策略；是否开放 Data API 需要根据实际访问模型单独确认。
- 创建 RLS 策略时必须同时考虑表权限和行策略，不能只开放角色而忽略数据归属条件。
- Java 后端当前使用的 `postgres` 账号权限较高，业务上线前应创建最小权限数据库角色。
- 结构变更后检查 Supabase Security Advisor 和 Performance Advisor；空表上的未使用索引提示属于预期，产生实际负载后再评估。

## 当前数据库对象

| 对象 | 用途 | 说明 |
| --- | --- | --- |
| `public.tcomm_dict` | 平台公共字典 | 使用 `dict_type + dict_code` 唯一标识字典项，RLS 已启用 |
| `public.tusr_user` | 用户主体 | 自增 ID；可空、可修改、全局唯一的登录名；user_status 字典约束；微信 UnionID 可为空 |
| `public.tusr_password_identity` | 账号密码身份 | 自增 ID；用户唯一；账号以用户主体的登录名为准 |
| `public.tusr_wechat_identity` | 微信应用身份 | wechat_channel 字典约束；AppID/OpenID 唯一 |

字典初始化包含 user_status（active、disabled、cancelled）和 wechat_channel（mini_program、website）。类型列固定，复合外键避免引用其他字典类型；应用同时检查 enabled。停用字典项不会删除已有用户，但会阻止对应登录。字典编码是协议约定，不应改名或扩展后期待应用自动增加新行为。

2026-09-30 用户与登录身份结构新增：远端已有 tcomm_dict 时，只执行 schema.sql 中用户结构和相应字典初始化部分；完整文件用于空数据库。执行远端变更后以 Supabase migration history 记录，不重复创建已有字典表。

2026-09-30 已有结构兼容：远端字典启用字段仍为 is_enabled，当前新库规范使用 enabled。此次未重命名旧字段；应用查询兼容两者，优先使用 enabled。新库继续使用 schema.sql 的最终结构。旧库字段统一需另行评估既有调用方。

2026-09-30 自增主键和登录名迁移：完整 SQL 留在 schema.sql 第 3 节的注释区域，旧库单独执行，不随空库初始化运行。保留旧 UUID 的 legacy 映射列，供数据核对和恢复使用；新库不创建这些过渡列。迁移需暂停应用写入，完成后同步部署新版并重启清空旧会话。登录名从密码身份迁入用户主体，密码哈希及身份关联不变。禁止在未备份和核验前清理 legacy 列。

该迁移已应用到 Foundation Supabase 项目。核验四张表的 id 均为 bigint/ALWAYS identity，身份表 user_id 为 bigint；迁移前后均为 1 个用户、1 条密码身份、0 条微信身份，旧 UUID 映射对应的密码关联完整保留。真实数据库测试在事务内写入并回滚，不保留测试用户，但自增序列会消耗编号，出现空号属正常行为。

2026-09-30 迁移后检查仅有 INFO：后端专用表启用 RLS 但未开放策略，以及小数据量下的未使用索引；没有新增安全警告。说明参见 [RLS 无策略提示](https://supabase.com/docs/guides/database/database-linter?lint=0008_rls_enabled_no_policy) 和 [未使用索引提示](https://supabase.com/docs/guides/database/database-linter?lint=0005_unused_index)。不为消除提示而开放访问或删除约束支持索引。
