/**
 * 基于 Java Time API 的通用日期时间格式化。
 *
 * <p>{@link com.lanran.foundation.toolkit.time.CommonTimeFormat} 集中提供跨项目通用的格式，
 * {@link com.lanran.foundation.toolkit.time.DateTimes} 负责格式化时间对象、即时时间和当前时间。</p>
 *
 * <p>格式化 {@code Instant} 和生成当前时间统一使用运行环境的系统默认时区。例如：</p>
 *
 * <pre>{@code
 * String date = DateTimes.formatNow(CommonTimeFormat.COMPACT_DATE);
 * Instant instant = Instant.now();
 * String timestamp = DateTimes.format(instant, CommonTimeFormat.DATE_TIME_SECOND);
 * }</pre>
 *
 * <p>如果多个字段必须表示同一时刻，应先捕获一个 {@code Instant}，再分别格式化，
 * 避免分别读取当前时间时跨越午夜。这里不放置字符串解析或重排、日期比较与计算、旧版
 * {@code Date}/{@code Calendar} 兼容、工作日、结算日和订单截止时间等业务规则，也不得依赖框架。</p>
 */
package com.lanran.foundation.toolkit.time;
