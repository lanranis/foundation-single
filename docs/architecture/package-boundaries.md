# 包结构与能力边界

## 目标

Foundation 是复制式项目模板。包结构用于控制代码依赖方向，使纯技术工具、框架支持、共享业务概念和具体业务能力保持清晰边界。

复制模板后，应将文档中的 `${basePackage}` 替换为新项目根包，例如 `com.lanran.inventory`。

## 总体结构

```text
${basePackage}
|
+-- Application.java
+-- toolkit
|   +-- text
|   +-- time
|   +-- id
|   +-- codec
|   +-- validation
|   +-- internal
+-- support
|   +-- web
|   +-- jackson
|   +-- spring
+-- shared
|   +-- <shared-concept>
+-- <business-feature>
    +-- api
    +-- application
    +-- domain
    +-- infrastructure
```

根包只保留应用入口和极少量全局声明，以保证 Spring Boot 默认组件扫描覆盖所有下级包。不得把普通业务类或工具类直接放在根包。

## 归属判断

```text
代码是否包含业务词汇或业务规则？
|
+-- 否 --> 是否依赖 Spring、Jackson、Servlet 等框架？
|          |
|          +-- 否 --> toolkit.<category>
|          +-- 是 --> support.<framework>
|
+-- 是 --> 是否只属于一个业务域？
           |
           +-- 是 --> <business-feature> 内对应层
           +-- 否 --> 是否已有至少两个真实使用方且语义完全一致？
                      |
                      +-- 是 --> shared.<shared-concept>
                      +-- 否 --> 继续保留在原业务域
```

调用次数多不等于可以进入 `shared`；归属取决于业务语义和所有权。

## 基础分区

### toolkit

`toolkit` 只承载业务无关的纯 Java 工具，原则上只依赖 JDK：

| 子包 | 允许内容 | 禁止内容 |
| --- | --- | --- |
| `text` | 通用文本检查、规范化、解析和格式处理 | 业务文案、业务字段规则、框架适配 |
| `time` | Java Time API 的通用格式化；`CommonTimeFormat` 管常用格式，`DateTimes` 统一使用系统默认时区 | 字符串解析或格式重排、日期比较与计算、旧版日期兼容、显式时区切换、工作日、结算日、订单截止时间等业务规则 |
| `id` | 通用标识生成、解析和格式处理 | 订单号、用户号等业务编号规则 |
| `codec` | 通用编码、解码和摘要转换 | 业务报文格式、业务对象序列化 |
| `validation` | 参数、状态和基础格式校验 | 订单、库存、用户等业务校验 |
| `internal` | toolkit 内部实现细节 | 对外稳定 API、临时杂物、框架代码 |

具体类不得直接放在 `toolkit` 一级包。禁止创建 `CommonUtils`、`GlobalUtils` 等含义模糊的类。

### support

`support` 隔离框架和第三方技术集成，可以依赖 `toolkit`：

| 子包 | 允许内容 | 禁止内容 |
| --- | --- | --- |
| `web` | 通用过滤器、HTTP 支持、Web 配置和异常映射 | 具体业务控制器、业务请求模型 |
| `jackson` | 全局 Jackson 配置、模块和通用序列化支持 | 单一业务域的序列化规则 |
| `spring` | 通用 Spring 配置和框架扩展 | 业务服务、业务策略、业务模型 |

使用框架不代表代码必然属于全局 `support`。如果实现包含业务语义，应放在对应业务域的 `infrastructure`。

### shared

`shared` 只承载多个业务域真正共享且语义一致的业务模型和约定：

- 默认先放在所属业务域。
- 至少出现两个真实使用方后才考虑提升。
- 不同使用方必须对名称、约束和生命周期具有相同理解。
- 具体类型进入概念子包，例如 `shared.money`，不直接堆放在 `shared`。
- 可以依赖 `toolkit`，不得依赖具体业务域或 `support`。

## 业务能力包

确定真实业务名称后，在根包下按能力纵向建包。例如订单能力使用 `${basePackage}.order`：

| 子包 | 职责 |
| --- | --- |
| `api` | 对外接口、控制器、请求与响应模型 |
| `application` | 用例编排、事务边界和应用服务 |
| `domain` | 领域模型、业务规则、领域服务和端口接口 |
| `infrastructure` | 数据库、文件、远程服务及端口实现 |

业务内部依赖方向建议为：

```text
api --> application --> domain
                         ^
                         |
                  infrastructure
```

依赖业务规则的常用代码仍属于业务能力，例如：

- 订单金额计算：`order.domain.pricing.OrderPriceCalculator`
- 库存编码规范化：`inventory.domain.sku.SkuNormalizer`
- 订单 Excel 导出：`order.infrastructure.excel.OrderExcelWriter`
- 订单导出流程：`order.application.export.OrderExportService`

不要使用 `OrderUtils`；按职责选择 `Calculator`、`Validator`、`Policy`、`Formatter`、`Parser`、`Mapper`、`Factory` 或 `Generator`。

时间工具示例：

```java
String date = DateTimes.formatNow(CommonTimeFormat.COMPACT_DATE);
String time = DateTimes.formatNow(CommonTimeFormat.TIME_SECOND);
String instant = DateTimes.format(instantValue, CommonTimeFormat.DATE_TIME_SECOND);
```

`toolkit.time` 只提供业务无关的格式化基础能力，统一使用运行环境的系统默认时区。交易日、结算日、有效期和截止时间判断应放在具体业务能力的 `domain` 层；需要字符串解析或多格式容错时，先在业务适配边界明确输入格式，再单独评估 `DateTimeStrings`。

接口 JSON 不用 `toolkit.time` 格式化：时间字段由 Jackson 直接输出 ISO-8601，展示格式交前端按用户时区与语言本地化。`toolkit.time` 只服务于后端直接生成、不再有前端接手的最终文本，例如导出文件、报表、通知文案和文件名。完整约定见 [数据库维护规则](../database/README.md)。

## 全局依赖方向

```text
Application/bootstrap --> business feature
business feature ------> shared
business feature ------> support
business feature ------> toolkit
shared ----------------> toolkit
support ---------------> toolkit
toolkit ---------------> JDK
```

反向依赖需要先通过 OpenSpec change 说明原因，不得为解决临时编译问题破坏边界。

## 模板复制检查清单

复制仓库创建新项目时，至少完成以下调整：

1. 修改 `settings.gradle.kts` 中的项目名称。
2. 修改 `build.gradle.kts` 中的 Group、版本和需要的依赖。
3. 将 `com.lanran.foundation` 重命名为新项目根包。
4. 重命名 `FoundationApplication` 和对应测试类。
5. 修改 `spring.application.name`。
6. 更新 README、`AGENTS.md` 和本架构文档中的项目名称及包名。
7. 删除模板中与新项目无关的示例或可选能力。
8. 执行 `./gradlew clean build javadoc` 验证复制结果。

## 持久层约定

默认采用 MyBatis-Plus 3.5.17（Apache 2.0，官方持续维护并提供 Spring Boot 4 starter）。
用于减少实体映射与通用 CRUD 的重复代码；MyBatis 是 SQL 优先的替代方案，jOOQ 更适合复杂查询和类型安全代码生成。
版本由项目显式固定，因为 Spring Boot BOM 不管理 MyBatis-Plus。

- 业务域的 `infrastructure.persistence.entity` 放持久化实体，`infrastructure.persistence.mapper` 放 Mapper，`infrastructure.persistence.repository` 放存储适配器；扫描及其他配置放 `infrastructure.config`，领域对象不包含 MyBatis 注解。
- 按表及职责拆分 Mapper；Repository 组合 Mapper 并转换领域快照，不直接继承通用 Service。
- 普通主键查询、条件查询和插入优先使用 `BaseMapper`、Lambda 条件构造器；锁、联表查询及原子更新使用显式 SQL。
- SQL 参数使用 `#{}` 绑定，禁止将用户输入拼接到 SQL 或 `${}`。
- 自增主键使用 `IdType.AUTO`，不使用框架默认的分布式 ID；插入时保留数据库默认值。
- `INSERT ... RETURNING` 使用 `@Select(affectData = true)` 并清理缓存，保证事务提交及回滚语义。
- 事务在应用层组织。事务级 advisory lock 和 `FOR UPDATE` 必须在同一数据源的 Spring 事务中执行。
- 当前版本号仅按原有 SQL 原子递增，未启用乐观锁插件；增加版本比对需要单独设计并发冲突处理。
- 禁用二级缓存并使用语句级一级缓存，避免同一事务内锁查询复用缓存结果。
- 用户 Mapper 仅在 `supabase` profile 启用，无数据库的默认启动方式保持可用。

持久化实体统一用 Lombok `@Getter`、`@Setter`，不手写访问器。
Lombok 使用 MIT 许可证，官方已支持 JDK 25，作为仅编译期依赖和注解处理器接入，版本由 Spring Boot BOM 管理；替代方案是手写或 IDE 生成访问器。
不对密码身份使用 `@Data`，避免自动生成的 `toString()` 输出密码哈希。

## 用户域目录组织

请求与响应按方向分包，基础设施按技术职责分包；父包不混放不同职责的类。

```text
user/
├── api/
│   ├── dto/request/       # 外部请求入参与校验
│   └── dto/response/      # 对外响应模型
├── application/          # 用例、事务组织与会话管理
├── domain/               # 领域模型
└── infrastructure/
    ├── config/           # 认证及 Mapper 扫描配置
    ├── wechat/           # 微信外部服务适配
    └── persistence/
        ├── entity/       # 数据库实体与字段映射
        ├── mapper/       # 数据库操作接口及 SQL
        └── repository/   # 组合 Mapper、转换领域快照
```

新增类依据职责进入相应子包，不直接堆入 `dto`、`infrastructure` 或 `persistence` 父包。
