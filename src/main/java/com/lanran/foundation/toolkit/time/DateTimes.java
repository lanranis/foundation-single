package com.lanran.foundation.toolkit.time;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;
import java.util.Locale;
import java.util.Objects;

/**
 * 无状态的 Java Time 格式化工具。
 *
 * <p>所有需要本地日期时间的操作统一使用运行环境的系统默认时区，不提供时区切换参数。</p>
 */
public final class DateTimes {

    /** 纯静态工具类，禁止实例化。 */
    private DateTimes() {}

    /**
     * 使用常用格式格式化 Java 时间值。
     *
     * @param value 包含目标格式所需字段的时间值
     * @param format 常用格式
     * @return 格式化后的字符串
     * @throws NullPointerException 参数为空时抛出
     * @throws IllegalArgumentException 时间值缺少格式所需字段时抛出
     */
    public static String format(TemporalAccessor value, CommonTimeFormat format) {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(format, "format");
        if (value instanceof Instant instant) {
            return format(instant, format);
        }
        return doFormat(value, format.formatter(), format.name());
    }

    /**
     * 使用指定格式器格式化 Java 时间值。
     *
     * @param value 包含目标格式所需字段的时间值
     * @param formatter 格式器
     * @return 格式化后的字符串
     * @throws NullPointerException 参数为空时抛出
     * @throws IllegalArgumentException 时间值缺少格式所需字段时抛出
     */
    public static String format(TemporalAccessor value, DateTimeFormatter formatter) {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(formatter, "formatter");
        if (value instanceof Instant instant) {
            return format(instant, formatter);
        }
        return doFormat(value, formatter, "指定格式器");
    }

    /**
     * 使用格式字符串格式化 Java 时间值。
     *
     * @param value 包含目标格式所需字段的时间值
     * @param pattern {@link DateTimeFormatter} 格式字符串
     * @return 格式化后的字符串
     * @throws NullPointerException 参数为空时抛出
     * @throws IllegalArgumentException 格式字符串无效或时间值缺少所需字段时抛出
     */
    public static String format(TemporalAccessor value, String pattern) {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(pattern, "pattern");
        if (value instanceof Instant instant) {
            return format(instant, pattern);
        }
        return doFormat(value, formatter(pattern), "pattern=" + pattern);
    }

    /**
     * 使用系统默认时区格式化即时时间。
     *
     * @param instant 即时时间
     * @param format 常用格式
     * @return 格式化后的字符串
     * @throws NullPointerException 参数为空时抛出
     */
    public static String format(Instant instant, CommonTimeFormat format) {
        Objects.requireNonNull(instant, "instant");
        Objects.requireNonNull(format, "format");
        return format(instant.atZone(ZoneId.systemDefault()), format);
    }

    /**
     * 使用系统默认时区和指定格式器格式化即时时间。
     *
     * @param instant 即时时间
     * @param formatter 格式器
     * @return 格式化后的字符串
     * @throws NullPointerException 参数为空时抛出
     */
    public static String format(Instant instant, DateTimeFormatter formatter) {
        Objects.requireNonNull(instant, "instant");
        Objects.requireNonNull(formatter, "formatter");
        return formatter.format(instant.atZone(ZoneId.systemDefault()));
    }

    /**
     * 使用系统默认时区和格式字符串格式化即时时间。
     *
     * @param instant 即时时间
     * @param pattern {@link DateTimeFormatter} 格式字符串
     * @return 格式化后的字符串
     * @throws NullPointerException 参数为空时抛出
     * @throws IllegalArgumentException 格式字符串无效时抛出
     */
    public static String format(Instant instant, String pattern) {
        Objects.requireNonNull(instant, "instant");
        Objects.requireNonNull(pattern, "pattern");
        return format(instant, formatter(pattern));
    }

    /**
     * 使用系统默认时区生成当前时间。
     *
     * @param format 常用格式
     * @return 当前时间字符串
     * @throws NullPointerException 格式为空时抛出
     */
    public static String formatNow(CommonTimeFormat format) {
        Objects.requireNonNull(format, "format");
        return format(ZonedDateTime.now(), format);
    }

    /**
     * 使用系统默认时区和指定格式器生成当前时间。
     *
     * @param formatter 格式器
     * @return 当前时间字符串
     * @throws NullPointerException 格式器为空时抛出
     */
    public static String formatNow(DateTimeFormatter formatter) {
        Objects.requireNonNull(formatter, "formatter");
        return formatter.format(ZonedDateTime.now());
    }

    /**
     * 使用系统默认时区和格式字符串生成当前时间。
     *
     * @param pattern {@link DateTimeFormatter} 格式字符串
     * @return 当前时间字符串
     * @throws NullPointerException 格式字符串为空时抛出
     * @throws IllegalArgumentException 格式字符串无效时抛出
     */
    public static String formatNow(String pattern) {
        Objects.requireNonNull(pattern, "pattern");
        return formatNow(formatter(pattern));
    }

    private static DateTimeFormatter formatter(String pattern) {
        return DateTimeFormatter.ofPattern(pattern, Locale.ROOT);
    }

    /**
     * 使用格式器格式化时间值，并将字段缺失引发的 {@link DateTimeException} 转换为带有可读描述的 {@link IllegalArgumentException}。
     *
     * @param value 待格式化的时间值
     * @param formatter 格式器
     * @param formatDesc 用于异常信息的格式描述
     * @return 格式化后的字符串
     * @throws IllegalArgumentException 时间值缺少格式所需字段时抛出
     */
    private static String doFormat(TemporalAccessor value, DateTimeFormatter formatter, String formatDesc) {
        try {
            return formatter.format(value);
        } catch (DateTimeException e) {
            throw new IllegalArgumentException(
                    "时间值 " + value.getClass().getName() + " 与格式 " + formatDesc + " 不兼容",
                    e);
        }
    }
}
