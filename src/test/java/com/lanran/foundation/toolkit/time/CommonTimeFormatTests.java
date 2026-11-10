package com.lanran.foundation.toolkit.time;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAccessor;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CommonTimeFormatTests {

    private static final LocalDate DATE = LocalDate.of(2026, 9, 4);
    private static final LocalTime TIME = LocalTime.of(8, 7, 6, 123_000_000);
    private static final LocalDateTime DATE_TIME = LocalDateTime.of(DATE, TIME);

    @ParameterizedTest
    @MethodSource("formatCases")
    void formatsExpectedValue(
            CommonTimeFormat format, TemporalAccessor value, String expected) {
        assertEquals(expected, format.formatter().format(value));
    }

    @Test
    void formatCasesCoverEveryEnumValue() {
        assertEquals(CommonTimeFormat.values().length, formatCases().count());
    }

    private static Stream<Arguments> formatCases() {
        return Stream.of(
                Arguments.of(CommonTimeFormat.DATE, DATE, "2026-09-04"),
                Arguments.of(CommonTimeFormat.DATE_CHINESE, DATE, "2026年09月04日"),
                Arguments.of(CommonTimeFormat.COMPACT_DATE, DATE, "20260904"),
                Arguments.of(CommonTimeFormat.TIME_MINUTE, TIME, "08:07"),
                Arguments.of(CommonTimeFormat.TIME_SECOND, TIME, "08:07:06"),
                Arguments.of(CommonTimeFormat.TIME_MILLISECOND, TIME, "08:07:06.123"),
                Arguments.of(CommonTimeFormat.COMPACT_TIME, TIME, "080706"),
                Arguments.of(CommonTimeFormat.DATE_TIME_MINUTE, DATE_TIME, "2026-09-04 08:07"),
                Arguments.of(CommonTimeFormat.DATE_TIME_SECOND, DATE_TIME, "2026-09-04 08:07:06"),
                Arguments.of(
                        CommonTimeFormat.DATE_TIME_MILLISECOND,
                        DATE_TIME,
                        "2026-09-04 08:07:06.123"),
                Arguments.of(CommonTimeFormat.COMPACT_DATE_TIME, DATE_TIME, "20260904080706"),
                Arguments.of(
                        CommonTimeFormat.ISO_LOCAL_DATE_TIME,
                        DATE_TIME,
                        "2026-09-04T08:07:06.123"));
    }
}
