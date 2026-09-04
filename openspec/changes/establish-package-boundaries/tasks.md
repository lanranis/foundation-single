## 1. 建立包结构

- [x] 1.1 创建 `toolkit` 及 `text`、`time`、`id`、`codec`、`validation`、`internal` 子包的 `package-info.java`，核对每个文件都说明允许内容与禁止依赖
- [x] 1.2 创建 `support` 及 `web`、`jackson`、`spring` 子包的 `package-info.java`，核对框架相关职责与依赖方向说明完整
- [x] 1.3 创建 `shared` 的 `package-info.java`，核对其中包含“至少两个真实使用方且语义一致”的准入规则

## 2. 记录架构约定

- [x] 2.1 新增 `docs/architecture/package-boundaries.md`，核对文档包含完整目录图、分区职责、依赖方向、命名规则、业务工具归属和模板复制检查清单
- [x] 2.2 更新 README 的项目结构与架构文档入口，并更新 `AGENTS.md` 的包准入和依赖约束，核对两处说明与设计一致

## 3. 验证

- [x] 3.1 执行 `./gradlew clean build javadoc`，验证所有包文档可以在 JDK 25 下编译、测试并生成 Javadoc
- [x] 3.2 检查源码树和 Git 状态，确认未创建虚构业务包、未加入运行逻辑或第三方依赖，并且所有新增文件均处于预期提交范围
