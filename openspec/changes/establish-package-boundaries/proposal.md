## Why

Foundation 作为复制式项目模板，需要在业务代码进入之前明确基础包的职责和依赖边界，避免 `util`、`common` 等目录逐步演变为无边界的杂物包。

## What Changes

- 在 `com.lanran.foundation` 下建立 `toolkit`、`support`、`shared` 三个一级能力分区。
- 为 `toolkit` 建立 `text`、`time`、`id`、`codec`、`validation`、`internal` 子包。
- 为 `support` 建立 `web`、`jackson`、`spring` 子包。
- 使用 `package-info.java` 让空包可以纳入版本管理，并在源码附近说明职责边界。
- 新增集中式包架构文档，说明准入规则、依赖方向、业务包模板和复制仓库后的重命名要求。
- 更新 README 与 `AGENTS.md`，使后续开发和自动化代理遵守相同约定。

## Capabilities

### New Capabilities

无。本变更只建立工程结构和开发约定，不改变应用的外部行为，因此声明 `skip_specs: true`。

### Modified Capabilities

无。

## Impact

- 新增的 Java 文件仅包含包级文档，不增加运行逻辑或公开工具 API。
- 不增加第三方依赖，不改变现有应用启动和打包行为。
- 后续工具类与业务代码需要遵守新的包归属和依赖方向。
