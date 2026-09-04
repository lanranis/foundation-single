# Foundation

Foundation 是面向单机部署的 Java 基础工程，用于沉淀其他项目可以复用的工程结构、基础能力和开发约定。仓库采用 OpenSpec 管理需求、设计和实施过程。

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
├── src/
│   ├── main/
│   │   ├── java/com/lanran/foundation/
│   │   └── resources/
│   └── test/
│       └── java/com/lanran/foundation/
└── openspec/
    ├── specs/
    └── changes/
```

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

应用默认监听 `8080` 端口。目前只提供基础 Web 运行环境，没有业务接口，也不依赖数据库、注册中心或消息中间件。

## OpenSpec 工作流

影响行为、接口、数据结构或工程能力的修改，应先在 `openspec/changes/` 中建立变更并完成 proposal、spec、design 和 tasks，再实施、验证和归档。已经生效的规格保存在 `openspec/specs/`。

更多项目约定见 [AGENTS.md](AGENTS.md)。
