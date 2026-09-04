## Context

仓库当前只有 OpenSpec 配置和项目级 `AGENTS.md`，尚无 Java 源码、构建脚本或运行产物。具体动机见 `proposal.md`，可验收行为见 `specs/foundation-runtime/spec.md`。本次设计以已确认的 `com.lanran:foundation` 和 `com.lanran.foundation` 为工程坐标。

## Goals / Non-Goals

**Goals:**

- 建立最小、清晰且能直接扩展的单模块 Spring Boot 工程。
- 固定构建工具和 Java 工具链，保证本地与后续部署环境行为一致。
- 产出可执行 Jar，并通过无需外部服务的测试验证应用上下文。

**Non-Goals:**

- 本次不设计业务模块、公共 API 或数据库模型。
- 本次不引入认证、缓存、消息队列、服务注册或容器编排。
- 本次不拆分多模块；出现明确的可复用模块边界后再通过独立 OpenSpec change 设计。

## Decisions

### 使用 Gradle Wrapper 9.7.1 和 Kotlin DSL

提交 `gradlew`、`gradlew.bat` 及 Wrapper 配置，将发行地址固定到 Gradle 9.7.1。构建配置使用 `settings.gradle.kts` 和 `build.gradle.kts`，以获得类型安全的脚本编辑体验。

备选方案是 Groovy DSL 或依赖机器全局安装的 Gradle。Groovy DSL 可用但类型提示较弱；全局 Gradle 无法保证构建版本一致，因此不采用。

### 使用 Java Toolchain 固定 Java 25

Gradle Java 插件配置语言版本 25 和 Adoptium 供应商，源码编码统一为 UTF-8。Settings 应用 Foojay Toolchains Resolver；本地不存在 JDK 25 时由 Gradle 自动获取 Eclipse Temurin 25，本地已有匹配版本时直接复用。自动获取的 JDK 只用于构建和测试，不改变系统级 Java 安装。

备选方案是继续兼容 Java 8 或选择 Java 21。Java 8 与当前 Spring Boot 主版本不兼容；Java 21 更保守，但不符合已确认的最新稳定 LTS 基线。

### 使用 Spring Boot 4.1.1 和 Gradle 原生 BOM

应用 Spring Boot Gradle 插件 4.1.1，并通过 `spring-boot-dependencies` 平台统一依赖版本，避免额外引入依赖管理插件。项目仅加入 Web Starter 和 Test Starter：Web Starter 让单机应用启动后持续提供服务能力，Test Starter 用于上下文验证。

备选方案是只使用核心 Starter，但无 Web 运行时的最小应用会在启动完成后退出，不符合“可部署并保持运行”的底座定位。Actuator 虽适合后续健康检查，但它会扩大本次能力范围，留待单独变更决定。

### 使用单一应用入口和最小配置

在 `com.lanran.foundation` 下提供唯一的 Spring Boot 应用入口。配置文件只声明应用名称，不绑定外部数据库、注册中心、消息系统或真实环境密钥。

### 以测试和打包作为初始化验收

使用 JUnit Platform 执行 `@SpringBootTest` 上下文测试，并通过完整的 `clean build` 同时验证编译、测试与可执行 Jar 生成。README 记录 JDK 前置条件、常用 Wrapper 命令和单机启动方式。

## Risks / Trade-offs

- [JDK 25 对部分旧插件或旧依赖的兼容性可能较弱] → 初始依赖保持最小，新增依赖时单独验证其 Java 25 和 Spring Boot 4 兼容性。
- [Spring Boot 4 属于新的主版本，迁移旧项目时存在 Jakarta API 等破坏性差异] → Foundation 定位为新项目底座，不承诺旧项目无修改接入；迁移需求另行设计。
- [仅有上下文测试无法覆盖真实端口启动和打包运行] → 初始化阶段先保证最小闭环；未来增加外部接口时补充切片测试和端到端测试。
- [直接使用最新 Gradle 小版本可能暴露第三方插件兼容问题] → 使用 Wrapper 锁定版本，并在每次升级前执行完整构建验证。

## Migration Plan

1. 添加 Gradle Kotlin DSL 构建配置和 9.7.1 Wrapper。
2. 添加 Spring Boot 应用入口、最小配置和上下文测试。
3. 添加 README 与仓库忽略规则。
4. 在 JDK 25 环境执行 `./gradlew clean build`，确认测试通过并生成可执行 Jar。

当前仓库没有既有运行系统或数据，不需要数据迁移。若初始化验证失败，可回退本变更新增的工程文件，OpenSpec 和原有说明文件不受影响。
