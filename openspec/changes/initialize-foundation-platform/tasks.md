## 1. 构建基线

- [x] 1.1 创建 `settings.gradle.kts`、`build.gradle.kts` 和 Gradle 9.7.1 Wrapper，运行 `./gradlew --version` 验证 Wrapper 版本为 9.7.1
- [x] 1.2 在构建脚本中配置 `com.lanran:foundation`、Java Toolchain 25、Spring Boot 4.1.1、原生依赖 BOM 和 UTF-8 编码，运行 `./gradlew tasks` 验证项目配置可加载

## 2. 最小应用

- [x] 2.1 在 `com.lanran.foundation` 下创建 Spring Boot 应用入口和仅包含应用名称的配置文件，运行 `./gradlew classes` 验证生产源码编译通过
- [x] 2.2 添加不依赖外部服务的 Spring Boot 上下文测试并启用 JUnit Platform，运行 `./gradlew test` 验证上下文测试通过

## 3. 仓库说明与清理规则

- [x] 3.1 添加适用于 Gradle、Java、IntelliJ IDEA 和 macOS 的 `.gitignore`，运行 `git status --short` 验证构建产物及本地 IDE 文件不进入待提交列表
- [x] 3.2 创建 README，记录 JDK 25、Gradle Wrapper、构建测试及单机启动方法，并更新 `AGENTS.md` 中已确认的版本与项目坐标，人工核对两份文档不存在待确认版本

## 4. 集成验证

- [x] 4.1 在 JDK 25 环境执行 `./gradlew clean build`，验证编译、自动化测试和可执行 Jar 打包全部成功
- [x] 4.2 启动生成的可执行 Jar，验证日志显示 Spring Boot 4.1.1 应用成功启动且无需数据库、注册中心或消息中间件，然后正常停止进程
