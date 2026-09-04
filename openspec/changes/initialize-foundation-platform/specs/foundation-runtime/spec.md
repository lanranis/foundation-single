## Purpose

为 Foundation 及基于它创建的项目提供一致、可重复验证的 Java 构建与单机运行基线，避免开发环境和交付环境因工具版本漂移产生差异。

## ADDED Requirements

### Requirement: 固定且可重复的构建基线
项目 SHALL 提供仓库内置的构建入口，并将构建工具固定为 Gradle 9.7.1，使开发者无需预先安装全局 Gradle 即可执行构建。

#### Scenario: 在受支持环境中执行完整验证
- **WHEN** 开发者在 JDK 25 环境中通过仓库构建入口执行清理与测试
- **THEN** 系统使用 Gradle 9.7.1 完成编译和全部自动化测试

### Requirement: 使用 Java 25 LTS
项目 SHALL 以 Java 25 作为源码编译、测试和运行基线，且 SHALL NOT 声明对 Java 8 的兼容性。

#### Scenario: 编译产物使用已确认的 Java 基线
- **WHEN** 项目完成构建
- **THEN** 生成的应用产物面向 Java 25，项目文档明确运行环境需要 JDK 25

### Requirement: 提供可独立启动的 Spring Boot 应用
项目 SHALL 提供基于 Spring Boot 4.1.1 的可执行应用产物，并能在单机环境中直接启动。

#### Scenario: 启动打包后的应用
- **WHEN** 操作者在 JDK 25 环境中启动构建生成的可执行应用包
- **THEN** 应用完成 Spring 上下文初始化并保持运行，且不要求预先配置外部数据库、注册中心或消息中间件

### Requirement: 自动验证应用上下文
项目 SHALL 包含自动化测试，用于验证基础 Spring Boot 应用上下文能够成功初始化。

#### Scenario: 执行测试任务
- **WHEN** 开发者运行项目测试任务
- **THEN** 应用上下文测试通过，测试过程不依赖外部服务
