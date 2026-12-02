package tools.jackson.databind.ext.javatime.util;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoField;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests to verify that output of {@link IsoDateTimeWriter} is exactly the same
 * as that of formatters it is used instead of.
 */
public class IsoDateTimeWriterTest
{
    // Counterparts of standard formatters that write at least 3 fraction digits:
    // same as ones that serializers use for `DateTimeFeature.ALWAYS_WRITE_SUBSECOND_DIGITS`

    private final static DateTimeFormatter SUBSECOND_LOCAL_TIME = new DateTimeFormatterBuilder()
            .appendValue(ChronoField.HOUR_OF_DAY, 2)
            .appendLiteral(':')
            .appendValue(ChronoField.MINUTE_OF_HOUR, 2)
            .appendLiteral(':')
            .appendValue(ChronoField.SECOND_OF_MINUTE, 2)
            .appendFraction(ChronoField.NANO_OF_SECOND, 3, 9, true)
            .toFormatter();

    private final static DateTimeFormatter SUBSECOND_LOCAL_DATE_TIME = new DateTimeFormatterBuilder()
            .append(DateTimeFormatter.ISO_LOCAL_DATE)
            .appendLiteral('T')
            .append(SUBSECOND_LOCAL_TIME)
            .toFormatter();

    private final static DateTimeFormatter SUBSECOND_OFFSET_DATE_TIME = new DateTimeFormatterBuilder()
            .append(SUBSECOND_LOCAL_DATE_TIME)
            .appendOffsetId()
            .toFormatter();

    private final static DateTimeFormatter SUBSECOND_ZONED_DATE_TIME = new DateTimeFormatterBuilder()
            .append(SUBSECOND_OFFSET_DATE_TIME)
            .optionalStart()
            .appendLiteral('[')
            .appendZoneRegionId()
            .appendLiteral(']')
            .toFormatter();

    private final static LocalTime[] TIMES = {
            LocalTime.MIN, LocalTime.MAX, LocalTime.NOON,
            LocalTime.of(1, 2), LocalTime.of(1, 2, 3), LocalTime.of(10, 15, 30),
            LocalTime.of(10, 15, 30, 1), LocalTime.of(10, 15, 30, 10),
            LocalTime.of(10, 15, 30, 100), LocalTime.of(10, 15, 30, 1_000),
            LocalTime.of(10, 15, 30, 1_001), LocalTime.of(10, 15, 30, 10_000),
            LocalTime.of(10, 15, 30, 100_000), LocalTime.of(10, 15, 30, 1_000_000),
            LocalTime.of(10, 15, 30, 10_000_000), LocalTime.of(10, 15, 30, 100_000_000),
            LocalTime.of(10, 15, 30, 123_000_000), LocalTime.of(10, 15, 30, 120_450_000),
            LocalTime.of(10, 15, 30, 123_456_000), LocalTime.of(10, 15, 30, 123_456_789),
            LocalTime.of(10, 15, 0, 500_000_000), LocalTime.of(0, 0, 0, 999_999_999)
    };

    private final static LocalDate[] DATES = {
            LocalDate.MIN, LocalDate.MAX,
            LocalDate.of(-10000, 1, 1), LocalDate.of(-9999, 12, 31), LocalDate.of(-1, 6, 15),
            LocalDate.of(0, 1, 1), LocalDate.of(1, 2, 3), LocalDate.of(99, 10, 20),
            LocalDate.of(999, 12, 31), LocalDate.of(1000, 1, 1), LocalDate.of(1969, 12, 31),
            LocalDate.of(1970, 1, 1), LocalDate.of(2024, 2, 29), LocalDate.of(2026, 12, 2),
            LocalDate.of(9999, 12, 31), LocalDate.of(10000, 1, 1), LocalDate.of(123456, 7, 8)
    };

    private final static ZoneOffset[] OFFSETS = {
            ZoneOffset.UTC, ZoneOffset.MIN, ZoneOffset.MAX,
            ZoneOffset.ofHours(1), ZoneOffset.ofHours(-5),
            ZoneOffset.ofHoursMinutes(5, 45), ZoneOffset.ofHoursMinutes(-9, -30),
            ZoneOffset.ofHoursMinutesSeconds(1, 2, 3), ZoneOffset.ofHoursMinutesSeconds(-1, -2, -3),
            ZoneOffset.ofTotalSeconds(1), ZoneOffset.ofTotalSeconds(-59),
            ZoneOffset.ofHoursMinutes(0, 30), ZoneOffset.ofHoursMinutes(0, -30)
    };

    private final static ZoneId[] ZONES = {
            ZoneId.of("UTC"), ZoneId.of("GMT"), ZoneId.of("Europe/Dublin"),
            ZoneId.of("America/New_York"), ZoneId.of("America/Port-au-Prince"),
            ZoneId.of("Asia/Kolkata"), ZoneId.of("Australia/Lord_Howe"), ZoneId.of("Etc/GMT-5"),
            ZoneId.of("UTC+01:00"), ZoneId.of("GMT-05:30"),
            ZoneOffset.UTC, ZoneOffset.ofHours(2), ZoneOffset.ofHoursMinutesSeconds(-1, -2, -3)
    };

    @Test
    public void localTime()
    {
        for (LocalTime time : TIMES) {
            char[] buf = new char[IsoDateTimeWriter.MAX_LOCAL_TIME_LENGTH + 2];
            int end = IsoDateTimeWriter.writeLocalTime(time, buf, 1, 0);
            assertEquals(time.format(DateTimeFormatter.ISO_LOCAL_TIME),
                    new String(buf, 1, end - 1));
            end = IsoDateTimeWriter.writeLocalTime(time, buf, 1, 3);
            assertEquals(time.format(SUBSECOND_LOCAL_TIME), new String(buf, 1, end - 1));
        }
    }

    @Test
    public void localDateTime()
    {
        for (LocalDateTime dateTime : _dateTimes()) {
            char[] buf = new char[IsoDateTimeWriter.MAX_LOCAL_DATE_TIME_LENGTH];
            int end = IsoDateTimeWriter.writeLocalDateTime(dateTime, buf, 0, 0);
            assertEquals(dateTime.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                    new String(buf, 0, end));
            end = IsoDateTimeWriter.writeLocalDateTime(dateTime, buf, 0, 3);
            assertEquals(dateTime.format(SUBSECOND_LOCAL_DATE_TIME), new String(buf, 0, end));
        }
    }

    @Test
    public void offsetDateTime()
    {
        for (LocalDateTime dateTime : _dateTimes()) {
            for (ZoneOffset offset : OFFSETS) {
                OffsetDateTime value = OffsetDateTime.of(dateTime, offset);
                assertEquals(value.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                        IsoDateTimeWriter.offsetDateTime(dateTime, offset, 0));
                assertEquals(value.format(SUBSECOND_OFFSET_DATE_TIME),
                        IsoDateTimeWriter.offsetDateTime(dateTime, offset, 3));
            }
        }
    }

    @Test
    public void zonedDateTime()
    {
        for (LocalDateTime dateTime : _dateTimes()) {
            // Zone rules can not be applied to extreme values
            if (Math.abs(dateTime.getYear()) > 200_000) {
                continue;
            }
            for (ZoneId zone : ZONES) {
                _verifyZonedDateTime(ZonedDateTime.of(dateTime, zone));
            }
        }
        // Gaps and overlaps
        final ZoneId dublin = ZoneId.of("Europe/Dublin");
        final LocalDateTime overlap = LocalDateTime.of(2026, 10, 25, 1, 30, 0, 500_000_000);
        _verifyZonedDateTime(ZonedDateTime.ofStrict(overlap, ZoneOffset.ofHours(1), dublin));
        _verifyZonedDateTime(ZonedDateTime.ofStrict(overlap, ZoneOffset.UTC, dublin));
        _verifyZonedDateTime(ZonedDateTime.of(LocalDateTime.of(2026, 3, 29, 1, 30), dublin));
    }

    private void _verifyZonedDateTime(ZonedDateTime value)
    {
        assertEquals(value.format(DateTimeFormatter.ISO_ZONED_DATE_TIME),
                IsoDateTimeWriter.zonedDateTime(value, 0));
        assertEquals(value.format(SUBSECOND_ZONED_DATE_TIME),
                IsoDateTimeWriter.zonedDateTime(value, 3));
    }

    @Test
    public void instant()
    {
        final DateTimeFormatter subSecondFormatter = SUBSECOND_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC);
        for (LocalDateTime dateTime : _dateTimes()) {
            final int year = dateTime.getYear();
            if ((year < 0) || (year > 9999)) {
                continue;
            }
            Instant value = dateTime.toInstant(ZoneOffset.UTC);
            assertEquals(value.toString(), IsoDateTimeWriter.instant(value, false));
            assertEquals(subSecondFormatter.format(value), IsoDateTimeWriter.instant(value, true));
        }
        // Values outside of 4-digit years are not handled
        final Instant first = LocalDateTime.of(0, 1, 1, 0, 0).toInstant(ZoneOffset.UTC);
        final Instant last = LocalDateTime.of(9999, 12, 31, 23, 59, 59, 999_999_999).toInstant(ZoneOffset.UTC);
        assertEquals("0000-01-01T00:00:00Z", IsoDateTimeWriter.instant(first, false));
        assertEquals("9999-12-31T23:59:59.999999999Z", IsoDateTimeWriter.instant(last, false));
        for (Instant value : new Instant[] { Instant.MIN, Instant.MAX,
                first.minusNanos(1), last.plusNanos(1) }) {
            assertNull(IsoDateTimeWriter.instant(value, false));
            assertNull(IsoDateTimeWriter.instant(value, true));
        }
    }

    private static List<LocalDateTime> _dateTimes()
    {
        List<LocalDateTime> result = new ArrayList<>();
        for (LocalDate date : DATES) {
            for (LocalTime time : TIMES) {
                result.add(LocalDateTime.of(date, time));
            }
        }
        return result;
    }
}
