## Why

Foundation 需要从 OpenSpec 空骨架初始化为可重复构建、可独立运行和可验证的 Java 基础工程，作为后续项目复用的技术底座。现在锁定已确认的稳定版本，可以在业务能力进入之前建立一致的开发与运行基线。

## What Changes

- 使用 Eclipse Temurin JDK 25 LTS 作为开发与运行基线。
- 使用 Gradle 9.7.1 Wrapper 和 Kotlin DSL 管理构建。
- 使用 Spring Boot 4.1.1 初始化最小可运行应用。
- 增加应用启动测试和 Gradle 构建验证。
- 补充仓库忽略规则和基础使用说明。

## Capabilities

### New Capabilities

- `foundation-runtime`: 定义 Foundation 工程的构建基线、应用启动能力和单机运行要求。

### Modified Capabilities

无。

## Impact

- 新增 Gradle Wrapper、Kotlin DSL 构建配置、Java 源码、测试及应用配置。
- 引入 Spring Boot 4.1.1 及其测试依赖。
- 开发和部署环境需要 JDK 25；不提供 JDK 8 兼容性。
- 不新增业务接口、数据库或分布式基础设施。
