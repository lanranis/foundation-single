## Why

复制 Foundation 创建的项目会反复需要将 Java 时间对象输出为统一字符串。集中提供业务无关、线程安全且时区行为明确的格式化能力，可以避免各业务包重复声明格式。

## What Changes

- 在 `toolkit.time` 中新增 `DateTimes` 格式化工具。
- 新增 `CommonTimeFormat`，集中声明常用日期、日期时间、毫秒、紧凑和 ISO 格式。
- 支持格式化 `LocalDate`、`LocalTime`、`LocalDateTime`、`OffsetDateTime`、`ZonedDateTime` 等 Java 时间对象。
- 支持使用自定义 `DateTimeFormatter` 或格式字符串输出。
- 格式化 `Instant` 和当前时间统一使用运行环境的系统默认时区，不公开时区或时钟参数。
- 对空参数、无效格式和时间类型与格式不匹配的情况提供明确失败行为。
- 增加覆盖常用格式、自定义格式、系统默认时区和异常边界的单元测试。

## Capabilities

### New Capabilities

- `date-time-formatting`: 定义业务无关的 Java 时间字符串格式化能力、内置格式和错误边界。

### Modified Capabilities

无。

## Impact

- 新增 `com.lanran.foundation.toolkit.time.DateTimes`、`CommonTimeFormat` 两个类型及对应测试，不复制参考类的万能工具类结构。
- 更新 `toolkit.time` 包说明和架构文档中的时间工具用法。
- 只使用 JDK `java.time`，不增加第三方依赖，也不改变 Spring Boot 应用行为。
- 本次不提供字符串解析或格式重排、时间比较、时间计算、旧版 `Date` 兼容、显式时区切换或业务日历规则。
