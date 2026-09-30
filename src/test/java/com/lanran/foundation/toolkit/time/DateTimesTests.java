package com.lanran.foundation.toolkit.time;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class DateTimesTests {
    private static final Instant FIXED_INSTANT = Instant.parse("2026-09-04T00:00:00Z");

    @Test
    void formatsSupportedJavaTimeValues() {
        assertEquals("2026-09-04", DateTimes.format(LocalDate.of(2026, 9, 4), CommonTimeFormat.DATE));
        assertEquals("08:07:06.123", DateTimes.format(LocalTime.of(8, 7, 6, 123_000_000), CommonTimeFormat.TIME_MILLISECOND));
        assertEquals("2026-09-04 08:07:06", DateTimes.format(LocalDateTime.of(2026, 9, 4, 8, 7, 6), CommonTimeFormat.DATE_TIME_SECOND));
        assertEquals("2026-09-04 08:00:00", DateTimes.format(FIXED_INSTANT.atZone(ZoneOffset.ofHours(8)), CommonTimeFormat.DATE_TIME_SECOND));
    }

    @Test
    void formatsWithCustomPatternOrFormatter() {
        LocalDateTime value = LocalDateTime.of(2026, 9, 4, 8, 7);
        assertEquals("04/09/2026 08:07", DateTimes.format(value, "dd/MM/yyyy HH:mm"));
        assertEquals("2026/09/04", DateTimes.format(value, DateTimeFormatter.ofPattern("yyyy/MM/dd")));
    }

    @Test
    void formatsInstantUsingSystemDefaultZone() {
        TimeZone previous = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            assertEquals("2026-09-04 00:00:00", DateTimes.format(FIXED_INSTANT, CommonTimeFormat.DATE_TIME_SECOND));
            assertEquals("2026-09-04 00:00:00", DateTimes.format(FIXED_INSTANT, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    @Test
    void formatsCurrentTimeUsingSystemDefaultZone() {
        String output = DateTimes.formatNow(CommonTimeFormat.DATE_TIME_SECOND);
        assertFalse(output.isBlank());
        assertEquals(19, output.length());
        assertFalse(DateTimes.formatNow("yyyyMMdd").isBlank());
    }

    @Test
    void rejectsInvalidArgumentsAndIncompatibleFields() {
        LocalDate fixedDate = LocalDate.of(2026, 9, 4);
        assertThrows(NullPointerException.class, () -> DateTimes.format(null, CommonTimeFormat.DATE));
        assertThrows(NullPointerException.class, () -> DateTimes.format(fixedDate, (CommonTimeFormat) null));
        assertThrows(NullPointerException.class, () -> DateTimes.format((Instant) null, CommonTimeFormat.DATE));
        assertThrows(NullPointerException.class, () -> DateTimes.format(null, "yyyy-MM-dd"));
        assertThrows(NullPointerException.class, () -> DateTimes.format((Instant) null, "yyyy-MM-dd"));
        assertThrows(NullPointerException.class, () -> DateTimes.formatNow((String) null));
        assertThrows(IllegalArgumentException.class, () -> DateTimes.format(fixedDate, "yyyy-MM-dd '"));

        IllegalArgumentException incompatible = assertThrows(IllegalArgumentException.class,
                () -> DateTimes.format(fixedDate, CommonTimeFormat.TIME_SECOND));
        assertTrue(incompatible.getCause() instanceof DateTimeException,
                "不兼容字段的异常应保留原始 DateTimeException 作为 cause");
        assertTrue(incompatible.getMessage().contains("TIME_SECOND"),
                "异常信息应包含具体格式名称，实际为：" + incompatible.getMessage());
        assertTrue(incompatible.getMessage().contains(LocalDate.class.getName()),
                "异常信息应包含时间值类型，实际为：" + incompatible.getMessage());
    }

    @Test
    void reusesFormattersSafelyAcrossThreads() {
        Set<String> results = ConcurrentHashMap.newKeySet();
        LocalDateTime value = LocalDateTime.of(2026, 9, 4, 8, 7, 6);
        IntStream.range(0, 1_000).parallel().forEach(index -> results.add(DateTimes.format(value, CommonTimeFormat.DATE_TIME_SECOND)));
        assertEquals(Set.of("2026-09-04 08:07:06"), results);
    }
}
