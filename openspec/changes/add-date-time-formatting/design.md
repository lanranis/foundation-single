## Context

当前 `toolkit.time` 只有包边界说明，尚未提供可复用实现。项目使用 JDK 25，能够直接使用不可变且线程安全的 `java.time.format.DateTimeFormatter`。具体行为契约见 `specs/date-time-formatting/spec.md`，变更动机见 `proposal.md`。

该项目会被复制为不同业务项目的底座，因此公共 API 需要保持小而稳定，并避免依赖 Spring、默认区域设置或可变的全局状态。对参考 `DateTimeUtils` 的调用检索表明，当前日期、当前时间和自定义当前时间格式是最集中的重复调用；参考类同时混合了解析、比较、计算和旧版日期兼容，不能整体复制。

## Goals / Non-Goals

**Goals:**

- 用少量重载统一常用格式、自定义格式和即时时间的格式化入口。
- 统一使用运行环境系统默认时区，覆盖高频的当前时间字符串生成场景。
- 让公共 API 不暴露时区和时钟参数，保持复制模板的调用方式简单。
- 复用 JDK 标准异常语义，同时为必填参数提供清晰的参数名。
- 将首期实现限制为两个职责清晰的类型，保持无状态、线程安全，并便于复制后的项目扩展格式集合。

**Non-Goals:**

- 不提供时区或时钟参数，也不提供完全无参数的 `now()`；当前时间入口仍必须指定输出格式。
- 不提供字符串解析或格式重排、日期比较、日期计算、时间区间、节假日或工作日规则；未来若确认需要字符串转换，再以独立职责评估 `DateTimeStrings`。
- 不提供旧版 `Date`、`Calendar` 与 `SimpleDateFormat` 兼容层。
- 不把业务展示语言、用户偏好时区或接口序列化策略放入工具类。

## Decisions

### 1. 使用 `CommonTimeFormat` 枚举承载内置格式

`CommonTimeFormat` 为每个枚举值持有一个预构造的 `DateTimeFormatter`，并通过只读方法暴露格式器。首批常量包括：

- `DATE`：`yyyy-MM-dd`
- `COMPACT_DATE`：`yyyyMMdd`
- `TIME_MINUTE`：`HH:mm`
- `TIME_SECOND`：`HH:mm:ss`
- `TIME_MILLISECOND`：`HH:mm:ss.SSS`
- `COMPACT_TIME`：`HHmmss`
- `DATE_TIME_MINUTE`：`yyyy-MM-dd HH:mm`
- `DATE_TIME_SECOND`：`yyyy-MM-dd HH:mm:ss`
- `DATE_TIME_MILLISECOND`：`yyyy-MM-dd HH:mm:ss.SSS`
- `COMPACT_DATE_TIME`：`yyyyMMddHHmmss`
- `ISO_LOCAL_DATE_TIME`：JDK ISO 本地日期时间格式器

模式格式器显式使用 `Locale.ROOT`，避免运行机器默认区域设置影响数字日期结果。选择枚举而不是公开字符串常量，是为了让调用方只依赖有类型的稳定格式标识，并集中复用线程安全的格式器。未选择可变注册表，因为模板底座暂时不需要运行时动态添加全局格式，且注册表会引入并发与命名冲突问题。

### 2. 用 `DateTimes` 提供无状态静态入口

`DateTimes` 是不可实例化的最终工具类，提供三组普通时间值入口：

- `format(TemporalAccessor, CommonTimeFormat)`
- `format(TemporalAccessor, DateTimeFormatter)`
- `format(TemporalAccessor, String pattern)`

使用 `TemporalAccessor` 可以统一支持 `LocalDate`、`LocalTime`、`LocalDateTime`、`OffsetDateTime` 和 `ZonedDateTime`，同时仍由 JDK 检查输入是否具备目标格式所需字段。选择统一入口而不是为每种时间类型提供重复重载，可减少公共 API 面积；类型与格式不兼容时保留 `DateTimeException` 的标准语义。

格式定义和格式化行为分别由 `CommonTimeFormat` 与 `DateTimes` 承担。当前不再按照参考类的五类职责机械创建五个类：比较和计算直接使用 `java.time`，字符串解析尚未进入范围，旧版日期兼容明确排除。

### 3. 为 `Instant` 使用系统默认时区

对应三种格式来源，仅提供不带时区参数的入口：

- `format(Instant, CommonTimeFormat)`
- `format(Instant, DateTimeFormatter)`
- `format(Instant, String pattern)`

实现使用 `ZoneId.systemDefault()` 将 `Instant` 转为带时区时间；普通 `TemporalAccessor` 入口收到 `Instant` 时也走同一默认时区路径。API 不提供跨时区转换能力，避免在底座中引入额外时区配置。

### 4. 当前时间格式化统一使用系统默认时区

为常用格式、自定义格式器和自定义格式字符串分别提供不带时间来源参数的 `formatNow(...)` 入口，内部使用 `ZonedDateTime.now()` 或等价的系统默认时区实现。

参考类的 `getDateYYYYMMDD`、`getTimeHHmmss`、`getCurrentTime` 和 `getCurrnetFormat` 均由上述入口覆盖，避免重复命名。调用方若要把同一时刻拆成日期、时间两个字段，应先捕获一个 `Instant`，再分别格式化，避免两次读取恰好跨越午夜。

### 5. 参数校验与异常沿用 JDK 语义

所有公开入口通过 `Objects.requireNonNull` 校验时间值、格式、格式器和格式字符串，并在消息中标明参数名。系统默认时区由 JDK 提供，不作为公开参数传入。自定义字符串通过 `DateTimeFormatter.ofPattern(pattern, Locale.ROOT)` 创建格式器：无效模式保留 `IllegalArgumentException`，字段不兼容保留 `DateTimeException`。

不包装为项目自定义异常，因为这是低层业务无关工具，包装会隐藏 JDK 已被广泛理解的失败原因，并迫使上层依赖额外异常类型。

### 6. 测试聚焦公共契约

使用现有 JUnit 5 测试栈进行参数化测试，覆盖全部内置格式、普通 Java 时间类型、自定义格式、系统默认时区下的 `Instant`、当前时间、空参数、格式不兼容以及并发复用。精确输出断言通过临时设置并恢复系统默认时区来保持确定性。

## Risks / Trade-offs

- [内置格式数量持续膨胀，逐渐混入业务展示约定] → 首批仅保留跨项目通用的纯数字与 ISO 格式；带中文、业务术语或用户偏好的格式留在业务包。
- [调用方把 `yyyy` 用于公元前或特殊纪年并期待预期外语义] → 当前能力面向常见业务日期输出；如未来需要严格历法或解析能力，单独提出变更并评估使用 `uuuu` 的兼容性。
- [统一 `TemporalAccessor` 入口把类型不兼容问题推迟到运行时] → 在 Javadoc 中列出兼容示例，并通过异常测试确保失败明确；相比大量重载，这一权衡保持了更小的模板 API。
- [公开格式器后调用方误以为可变] → Javadoc 明确说明 JDK 格式器不可变、可安全复用，不暴露任何可变配置。
- [同一业务流程分别调用两次当前日期与当前时间可能跨越午夜] → 文档要求需要同一时刻的多个结果时先捕获一个 `Instant`，再复用默认时区格式化。
- [默认时区随部署机器配置变化，导致跨环境字符串不同] → 这是本次明确选择的行为；部署文档需说明运行环境时区要求，跨环境一致性不属于本工具保证范围。

## Migration Plan

1. 新增格式枚举和工具类，不修改现有调用方，因此不存在数据或配置迁移。
2. 增加测试与文档后执行完整构建和 Javadoc 校验。
3. 若需回滚，删除新增类、测试和文档说明即可；没有持久化状态或外部接口需要恢复。
