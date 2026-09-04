## Context

当前 Java 源码只有根包下的 `FoundationApplication`，项目定位已经确定为“复制仓库后重命名并继续开发”的单模块模板。具体动机见 `proposal.md`。本次结构需要同时服务纯技术工具、框架适配和未来业务域，并避免在没有真实业务名称时制造占位包。

## Goals / Non-Goals

**Goals:**

- 让每个基础包都有单一、可解释的准入标准。
- 保持底层工具与 Spring、Jackson、Servlet 等框架解耦。
- 为未来按业务能力纵向组织代码保留清晰位置。
- 让包边界在源码和集中式文档中都能被开发者发现。

**Non-Goals:**

- 本次不实现任何具体工具方法或业务功能。
- 本次不创建名称未知的业务占位包。
- 本次不引入 ArchUnit 等架构测试依赖；先以结构、包文档和项目约定建立边界。
- 本次不拆分 Gradle 多模块工程。

## Decisions

### 根包只保留应用入口

`FoundationApplication` 继续放在 `com.lanran.foundation` 根包，以利用 Spring Boot 默认的向下组件扫描。除应用入口和极少量全局声明外，新代码不得直接堆放在根包。

### toolkit 只承载业务无关的纯 Java 工具

`com.lanran.foundation.toolkit` 是纯技术工具分区，原则上只依赖 JDK，不依赖 Spring、Jackson、Servlet，也不出现订单、库存、用户等业务词汇。一级包下不直接放具体工具类，必须进入职责明确的子包：

- `text`：通用文本处理。
- `time`：不包含业务日历规则的日期时间处理。
- `id`：通用标识生成、解析和格式处理。
- `codec`：通用编码、解码和摘要转换。
- `validation`：业务无关的参数与状态校验。
- `internal`：toolkit 的非承诺实现细节，其他分区不得直接依赖。

备选名称 `util` 和 `common` 边界过宽，容易积累无关代码，因此不采用。

### support 隔离框架和技术集成

`com.lanran.foundation.support` 放置依赖具体框架或第三方库的基础支持：

- `web`：Spring Web、Servlet、HTTP 层的通用支持。
- `jackson`：Jackson 配置、模块和序列化支持。
- `spring`：不专属于 Web 或 Jackson 的 Spring 基础设施。

support 可以依赖 toolkit，但 toolkit 不得反向依赖 support。业务相关的框架实现仍应保留在对应业务域的 infrastructure 包，而不是因为使用了框架就移动到全局 support。

### shared 只承载跨业务域共享的业务概念

`com.lanran.foundation.shared` 用于多个真实业务域语义一致的共享模型和约定。代码默认先留在所属业务域，只有出现至少两个真实使用方且语义完全一致时才提升到 shared。shared 可以依赖 toolkit，但不得依赖具体业务域。

### 未来业务代码按能力纵向组织

复制模板并确定真实业务名称后，在根包下创建业务能力包，例如 `order`、`inventory`。每个业务包按实际需要使用 `api`、`application`、`domain`、`infrastructure` 子包，不预先创建空的 `<business-feature>` 目录。

整体依赖方向为：

```text
Application/bootstrap --> business feature
business feature ------> shared
business feature ------> support
business feature ------> toolkit
shared ----------------> toolkit
support ---------------> toolkit
toolkit ---------------> JDK
```

### 用 package-info 和架构文档双重说明

每个本次建立的包都包含 `package-info.java`，简要说明该包允许和禁止承载的内容。`docs/architecture/package-boundaries.md` 提供完整目录图、依赖方向、命名规则、业务工具归属判断和复制模板后的重命名要求。README 提供入口链接，`AGENTS.md` 固化执行规则。

## Risks / Trade-offs

- [先建立空分区可能产生结构噪声] → 每个包使用 `package-info.java` 承载真实边界说明，不添加无意义 `.gitkeep`，也不创建未知业务包。
- [文档约定无法像模块或架构测试一样强制依赖方向] → 初期保持零额外依赖；出现足够代码后再评估 ArchUnit 或多模块隔离。
- [shared 可能成为新的杂物包] → 采用“两个真实使用方且语义一致”准入规则，并禁止 `SharedUtils`、`CommonUtils` 等模糊命名。
- [复制模板后忘记重命名根包] → 在架构文档中提供复制检查清单，要求同步修改 Group、Artifact、根包和应用入口。

## Migration Plan

1. 创建 toolkit、support、shared 的包目录与 `package-info.java`。
2. 新增集中式包边界架构文档。
3. 更新 README 和 `AGENTS.md` 的结构与约定入口。
4. 执行完整构建和测试，确认包文档不会改变应用行为。

本变更只新增结构和文档，不迁移现有代码。回退时删除新增包文档并还原文档链接即可。
