# Foundation

Foundation 是面向单机部署的 Java 基础工程，用于沉淀其他项目可以复用的工程结构、基础能力和开发约定。初版开发直接实现和验证；OpenSpec 已集成但暂不使用，待用户确认稳定版本后用于后续迭代。

## 技术基线

| 项目 | 版本或约定 |
| --- | --- |
| JDK | Eclipse Temurin 25 LTS |
| Gradle | 9.7.1 Wrapper |
| 构建脚本 | Kotlin DSL |
| Spring Boot | 4.1.1 |
| Group | `com.lanran` |
| Artifact | `foundation` |
| 基础包名 | `com.lanran.foundation` |

项目不兼容 JDK 8。构建配置可以在本机缺少 JDK 25 时自动获取 Temurin 25，用于编译和测试；直接运行打包后的应用仍需要 JDK 25。

## 项目结构

```text
.
├── build.gradle.kts
├── settings.gradle.kts
├── gradle/wrapper/
├── docs/architecture/
│   └── package-boundaries.md
├── src/
│   ├── main/
│   │   ├── java/com/lanran/foundation/
│   │   │   ├── FoundationApplication.java
│   │   │   ├── toolkit/
│   │   │   ├── support/
│   │   │   └── shared/
│   │   └── resources/
│   └── test/
│       └── java/com/lanran/foundation/
└── openspec/
    ├── specs/
    └── changes/
```

## 包架构

- `toolkit`：不包含业务语义、原则上只依赖 JDK 的纯 Java 工具。
- `support`：Spring、Jackson、Servlet 等框架和第三方技术支持。
- `shared`：至少被两个真实业务域使用且语义完全一致的共享业务概念。
- 具体业务在确定名称后按 `api`、`application`、`domain`、`infrastructure` 纵向组织。

完整的准入标准、依赖方向、命名规则及模板复制检查清单见 [包结构与能力边界](docs/architecture/package-boundaries.md)。

## 构建与测试

仓库已包含 Gradle Wrapper，不需要安装全局 Gradle：

```bash
./gradlew clean build
./gradlew test
```

## 本地运行

开发时直接运行：

```bash
./gradlew bootRun
```

或者先构建，再运行可执行 Jar：

```bash
java -jar build/libs/foundation-0.1.0-SNAPSHOT.jar
```

应用默认监听 `8080` 端口。默认 profile 提供基础运行环境；启用 supabase 后提供账号密码登录和微信登录后端接口，使用方法见 [用户与登录](docs/user-auth.md)。微信真实授权还需配置各应用凭据。

## OpenSpec 工作流

数据库连接、命名、结构、初始化数据和权限约定见 [数据库维护规则](docs/database/README.md)，可执行的完整数据库结构和初始化数据见 [数据库初始化脚本](docs/database/schema.sql)。通过 `supabase` profile 启用数据库，默认构建不访问云数据库。

初版期间暂停 OpenSpec 工作流，既有文档保留供参考，不作为开发门槛。用户确认稳定版本并恢复使用后，影响行为、接口、数据结构或工程能力的迭代再建立 change，完成设计、实施、验证和归档。已经生效的规格保存在 `openspec/specs/`。

更多项目约定见 [AGENTS.md](AGENTS.md)。
