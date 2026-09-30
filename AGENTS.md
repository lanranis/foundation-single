# Foundation 项目说明

## 项目定位

Foundation 是其他项目的基础底座，面向单机部署场景。项目用于沉淀可复用的工程结构、基础能力和开发约定；具体业务能力应保持可选，避免基础层与某个业务域强耦合。

本项目已集成 OpenSpec，但初版开发期间暂停使用。当前以用户确认的需求、实际代码、测试和项目文档为依据，直接实现并验证；待用户确认系统达到稳定版本后，再在后续迭代恢复 OpenSpec。保留既有产物，不要求初版补建、更新或归档 change。

## 当前状态

- 仓库已经初始化为可构建、可测试、可独立启动的单模块 Spring Boot 工程。
- 已存在 `openspec/config.yaml`，OpenSpec 使用 `spec-driven` 模式。
- 项目坐标为 `com.lanran:foundation`，基础包名为 `com.lanran.foundation`。

## 技术基线

| 项目 | 约定 |
| --- | --- |
| 运行形态 | 单机部署 |
| 开发语言 | Java |
| JDK | Eclipse Temurin 25 LTS |
| 构建工具 | Gradle 9.7.1 Wrapper |
| 构建脚本 | 优先使用 Kotlin DSL（`build.gradle.kts`） |
| 应用框架 | Spring Boot 4.1.1 |
| 规格管理 | OpenSpec（spec-driven） |

项目使用 Gradle Wrapper 固定构建版本，并通过 Java Toolchain 固定 JDK 25，确保开发机和部署环境得到一致的构建结果。本机未安装 JDK 25 时，构建可以自动获取 Temurin 25；运行可执行 Jar 的环境必须提供 JDK 25。

## 基础命令

- 完整构建：`./gradlew clean build`
- 执行测试：`./gradlew test`
- 开发运行：`./gradlew bootRun`
- 运行产物：`java -jar build/libs/foundation-0.1.0-SNAPSHOT.jar`

## 包结构与依赖边界

- 根包只保留应用入口和极少量全局声明，不直接堆放工具类或业务类。
- `toolkit` 只放业务无关的纯 Java 工具，原则上只依赖 JDK，不得依赖 Spring、Jackson、Servlet、`support`、`shared` 或业务包。
- `toolkit` 下的具体类必须进入 `text`、`time`、`id`、`codec`、`validation` 等职责明确的子包；`internal` 不构成稳定 API。
- `support` 隔离 Spring、Jackson、Servlet 等框架能力，可以依赖 `toolkit`，不得承载业务规则或依赖具体业务包。
- `shared` 只放至少被两个真实业务域使用且语义完全一致的业务概念，可以依赖 `toolkit`，不得依赖具体业务域或 `support`。
- 依赖业务的常用代码默认留在对应业务域，根据职责放入 `api`、`application`、`domain` 或 `infrastructure`，不得因为调用次数多就移动到 `toolkit` 或 `shared`。
- 禁止使用 `CommonUtils`、`GlobalUtils`、`SharedUtils` 等模糊命名；优先使用 `Calculator`、`Validator`、`Policy`、`Formatter`、`Parser`、`Mapper`、`Factory` 或 `Generator` 表达职责。
- 不预建名称未知的业务空包；复制模板并确定业务能力后再按需创建。

详细规则见 `docs/architecture/package-boundaries.md`。

## OpenSpec 基本用法

OpenSpec 目录是需求与实现之间的事实依据：

- `openspec/config.yaml`：OpenSpec 项目配置。
- `openspec/specs/`：已经生效的项目规格。
- `openspec/changes/`：正在设计或实现的变更。
- `openspec/changes/archive/`：已经完成并归档的变更。

以下工作流程仅在稳定版本后恢复 OpenSpec 时适用，初版开发不作为实施前置条件：

1. 对需要改变行为、接口、数据结构或工程能力的工作，先创建 OpenSpec change。
2. 评审并确认 proposal、spec 和 tasks，再开始实现。
3. 实现时按 tasks 推进，并同步必要的测试与文档。
4. 验证实现符合规格后，将 change 归档。

初版期间所有开发直接按已确认需求实施，仍需同步必要文档并完成测试，不因缺少 OpenSpec 产物暂停。

## 工程约定

- Java 使用四空格缩进；字段逐项声明，字段与方法之间、相邻方法之间保留一行空行。
- 控制分支使用花括号，不压缩为单行；使用明确导入，避免通配符导入。
- 公开请求 DTO 放在 api.dto.request，响应 DTO 放在 api.dto.response，使用普通 Java 类并补充必要校验注解。
- 公开类、接口方法及重要字段提供清晰的中文 Javadoc；内部不可变快照可按职责使用 record。

- 基础能力应模块边界清晰、默认配置安全，并允许上层项目覆盖。
- 保持单机可运行，不默认依赖 Kubernetes、服务注册中心或分布式中间件。
- 新增外部依赖前说明用途、维护状态、许可证以及可替代方案。
- 依赖版本优先由 Spring Boot 的依赖管理统一控制，确有必要时才单独覆盖。
- 配置与密钥分离；密码、令牌、私钥和真实环境配置不得提交到仓库。
- 每项行为变更应包含相应测试；修复缺陷时优先补充可复现问题的测试。
- 提交前至少执行 `./gradlew clean build`，完成编译、自动化测试和打包验证。

## 数据库表命名

- 业务表名使用 `t<domain>_<entity>[_<qualifier>...]`，其中 `t` 是固定表前缀，领域标识紧跟 `t`。
- 表名使用小写英文和下划线，优先使用单数名词。
- 表名优先控制在 4 个英文语义单词以内，固定前缀 `t` 不计入；不得为了压缩数量而损害准确性和可读性，确实无法准确压缩时允许放宽。
- 领域标识必须统一登记后使用；平台公共约定领域当前使用 `comm`。
- 平台统一字典表命名为 `tcomm_dict`。
- 业务表（含用户及身份表）统一使用 `bigint generated always as identity` 自增 `id`；主键无业务含义，Java 使用 `Long`，外键使用 `bigint`。
- 用户 ID 不对外暴露；登录名是可修改的唯一登录标识，微信首次登录允许为空，不能代替稳定的内部 ID 用于外键、会话或授权。
- 完整数据库维护规范和例外条件见 `docs/database/README.md`。
- 所有数据库结构和必要初始化数据集中维护在 `docs/database/schema.sql`；表、约束、索引、注释、RLS 与初始化数据按类型分区并写明说明，不按表拆分文件，禁止只修改远端数据库。

## 实施边界

- 未经确认，不擅自升级或替换 JDK、Gradle、Spring Boot 及关键基础依赖。
- 未经规格说明，不把特定业务逻辑放入基础底座。
- 不为单机部署场景预先引入不必要的分布式复杂度。
- 修改既有文件时采用最小改动，并保留用户尚未提交的内容。

## 后续演进事项

- 首批需要纳入底座的基础能力。
- 是否增加健康检查、统一异常处理和可观测性能力。
- 出现清晰的复用边界后，是否拆分为多模块工程。

初版后续能力直接实施和验证；用户确认稳定版本并恢复 OpenSpec 后，后续迭代再通过独立 change 管理。
