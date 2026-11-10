package com.lanran.foundation.toolkit.time;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * 跨业务可复用的常用日期时间格式。
 *
 * <p>每个枚举值持有的 {@link DateTimeFormatter} 都不可变且线程安全，可以在多个线程之间复用。</p>
 */
public enum CommonTimeFormat {

    /** 日期，例如 {@code 2026-09-04}。 */
    DATE("yyyy-MM-dd"),

    /**
     * 中文日期，例如 {@code 2026年09月04日}。
     *
     * <p>仅用于后端直接生成给人看的最终文本，如导出文件、报表、通知文案；
     * 接口 JSON 输出统一使用 ISO-8601，展示格式由前端按用户时区与语言本地化。
     */
    DATE_CHINESE("yyyy年MM月dd日"),

    /** 紧凑日期，例如 {@code 20260904}。 */
    COMPACT_DATE("yyyyMMdd"),

    /** 精确到分钟的时间，例如 {@code 08:07}。 */
    TIME_MINUTE("HH:mm"),

    /** 精确到秒的时间，例如 {@code 08:07:06}。 */
    TIME_SECOND("HH:mm:ss"),

    /** 精确到毫秒的时间，例如 {@code 08:07:06.123}。 */
    TIME_MILLISECOND("HH:mm:ss.SSS"),

    /** 紧凑时间，例如 {@code 080706}。 */
    COMPACT_TIME("HHmmss"),

    /** 精确到分钟的日期时间，例如 {@code 2026-09-04 08:07}。 */
    DATE_TIME_MINUTE("yyyy-MM-dd HH:mm"),

    /** 精确到秒的日期时间，例如 {@code 2026-09-04 08:07:06}。 */
    DATE_TIME_SECOND("yyyy-MM-dd HH:mm:ss"),

    /** 精确到毫秒的日期时间，例如 {@code 2026-09-04 08:07:06.123}。 */
    DATE_TIME_MILLISECOND("yyyy-MM-dd HH:mm:ss.SSS"),

    /** 紧凑日期时间，例如 {@code 20260904080706}。 */
    COMPACT_DATE_TIME("yyyyMMddHHmmss"),

    /** ISO 本地日期时间，例如 {@code 2026-09-04T08:07:06.123}。 */
    ISO_LOCAL_DATE_TIME(DateTimeFormatter.ISO_LOCAL_DATE_TIME);

    private final DateTimeFormatter formatter;

    CommonTimeFormat(String pattern) {
        this(DateTimeFormatter.ofPattern(pattern, Locale.ROOT));
    }

    CommonTimeFormat(DateTimeFormatter formatter) {
        this.formatter = formatter;
    }

    /**
     * 返回当前常用格式对应的不可变格式器。
     *
     * @return 可安全并发复用的格式器
     */
    public DateTimeFormatter formatter() {
        return formatter;
    }
}
