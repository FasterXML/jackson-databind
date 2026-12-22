package tools.jackson.databind.ext.javatime;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.DateTimeFeature;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests to verify that default (ISO-8601) textual representations, for which
 * optimized handling is used instead of {@link DateTimeFormatter}, are written
 * and read same as with the formatters.
 */
public class DefaultFormatReadWriteTest extends DateTimeTestBase
{
    private final ObjectMapper MAPPER = mapperBuilder()
            .disable(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
            .build();

    private final static LocalDateTime[] DATE_TIMES = {
            LocalDateTime.of(1970, 1, 1, 0, 0),
            LocalDateTime.of(1999, 12, 31, 23, 59, 59),
            LocalDateTime.of(2024, 2, 29, 10, 15, 30, 500_000_000),
            LocalDateTime.of(2026, 12, 2, 1, 2, 3, 123_000_000),
            LocalDateTime.of(2026, 3, 29, 1, 30, 0, 123_456_000),
            LocalDateTime.of(2026, 10, 25, 1, 30, 0, 123_456_789),
            LocalDateTime.of(1, 1, 1, 0, 0, 0, 1),
            LocalDateTime.of(9999, 12, 31, 23, 59, 59, 999_999_999),
            // not handled by optimized reading (but are by writing)
            LocalDateTime.of(-44, 3, 15, 12, 0),
            LocalDateTime.of(12345, 6, 7, 8, 9, 10)
    };

    private final static ZoneOffset[] OFFSETS = {
            ZoneOffset.UTC, ZoneOffset.ofHours(1), ZoneOffset.ofHoursMinutes(-9, -30),
            ZoneOffset.ofHoursMinutesSeconds(5, 45, 30), ZoneOffset.MIN, ZoneOffset.MAX
    };

    private final static ZoneId[] ZONES = {
            ZoneId.of("UTC"), ZoneId.of("Europe/Dublin"), ZoneId.of("America/New_York"),
            ZoneId.of("Asia/Kolkata"), ZoneId.of("UTC+01:00"), ZoneOffset.ofHours(-3),
            ZoneId.of("America/Port-au-Prince"), ZoneId.of("Etc/GMT+5"), ZoneId.of("Etc/GMT-14")
    };

    @Test
    public void localTime() throws Exception
    {
        for (LocalDateTime dt : DATE_TIMES) {
            LocalTime value = dt.toLocalTime();
            String json = q(value.format(DateTimeFormatter.ISO_LOCAL_TIME));
            assertEquals(json, MAPPER.writeValueAsString(value));
            assertEquals(value, MAPPER.readValue(json, LocalTime.class));
        }
    }

    @Test
    public void localDate() throws Exception
    {
        for (LocalDateTime dt : DATE_TIMES) {
            LocalDate value = dt.toLocalDate();
            String json = q(value.toString());
            assertEquals(json, MAPPER.writeValueAsString(value));
            assertEquals(value, MAPPER.readValue(json, LocalDate.class));
        }
    }

    @Test
    public void localDateTime() throws Exception
    {
        for (LocalDateTime value : DATE_TIMES) {
            String json = q(value.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
            assertEquals(json, MAPPER.writeValueAsString(value));
            assertEquals(value, MAPPER.readValue(json, LocalDateTime.class));
        }
    }

    @Test
    public void offsetTime() throws Exception
    {
        for (LocalDateTime dt : DATE_TIMES) {
            for (ZoneOffset offset : OFFSETS) {
                OffsetTime value = OffsetTime.of(dt.toLocalTime(), offset);
                String json = q(value.toString());
                assertEquals(json, MAPPER.writeValueAsString(value));
                assertEquals(value, MAPPER.readValue(json, OffsetTime.class));
                // seconds are optional when reading, not always written by `toString()`
                assertEquals(value, MAPPER.readValue(
                        q(value.format(DateTimeFormatter.ISO_OFFSET_TIME)), OffsetTime.class));
            }
        }
    }

    @Test
    public void offsetDateTime() throws Exception
    {
        for (LocalDateTime dt : DATE_TIMES) {
            for (ZoneOffset offset : OFFSETS) {
                OffsetDateTime value = OffsetDateTime.of(dt, offset);
                String json = q(value.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
                assertEquals(json, MAPPER.writeValueAsString(value));
                assertEquals(value, MAPPER.readValue(json, OffsetDateTime.class));
            }
        }
    }

    @Test
    public void offsetDateTimeAdjustedToContextTimeZone() throws Exception
    {
        final ObjectMapper mapper = mapperBuilder()
                .enable(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                .defaultTimeZone(TimeZone.getTimeZone("America/New_York"))
                .build();
        OffsetDateTime value = OffsetDateTime.of(DATE_TIMES[2], ZoneOffset.ofHours(1));
        OffsetDateTime result = mapper.readValue(
                q(value.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)), OffsetDateTime.class);
        assertEquals(value.toInstant(), result.toInstant());
        assertEquals(ZoneOffset.ofHours(-5), result.getOffset());
    }

    @Test
    public void zonedDateTime() throws Exception
    {
        final ObjectMapper withZoneIdMapper = mapperBuilder()
                .disable(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                .enable(DateTimeFeature.WRITE_DATES_WITH_ZONE_ID)
                .build();
        for (LocalDateTime dt : DATE_TIMES) {
            for (ZoneId zone : ZONES) {
                ZonedDateTime value = ZonedDateTime.of(dt, zone);

                // By default written without zone id; so only offset can be retained
                String json = q(value.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
                assertEquals(json, MAPPER.writeValueAsString(value));
                assertEquals(ZonedDateTime.of(value.toLocalDateTime(), value.getOffset()),
                        MAPPER.readValue(json, ZonedDateTime.class));

                json = q(value.format(DateTimeFormatter.ISO_ZONED_DATE_TIME));
                assertEquals(json, withZoneIdMapper.writeValueAsString(value));
                assertEquals(ZonedDateTime.from(DateTimeFormatter.ISO_ZONED_DATE_TIME.parse(unq(json))),
                        withZoneIdMapper.readValue(json, ZonedDateTime.class));
            }
        }
    }

    @Test
    public void instant() throws Exception
    {
        for (LocalDateTime dt : DATE_TIMES) {
            Instant value = dt.toInstant(ZoneOffset.UTC);
            String json = q(value.toString());
            assertEquals(json, MAPPER.writeValueAsString(value));
            assertEquals(value, MAPPER.readValue(json, Instant.class));
        }
        for (Instant value : new Instant[] { Instant.MIN, Instant.MAX, Instant.EPOCH }) {
            String json = q(value.toString());
            assertEquals(json, MAPPER.writeValueAsString(value));
            assertEquals(value, MAPPER.readValue(json, Instant.class));
        }
        // Offset is accepted as well
        assertEquals(Instant.parse("2026-12-02T09:15:30.5Z"),
                MAPPER.readValue(q("2026-12-02T10:15:30.5+01:00"), Instant.class));
    }

    @Test
    public void yearAndMonthTypes() throws Exception
    {
        for (LocalDateTime dt : DATE_TIMES) {
            YearMonth yearMonth = YearMonth.from(dt);
            if (yearMonth.getYear() <= 9999) { // sign for 5-digit years is not accepted
                assertEquals(yearMonth, MAPPER.readValue(q(yearMonth.toString()), YearMonth.class));
            }
            MonthDay monthDay = MonthDay.from(dt);
            assertEquals(monthDay, MAPPER.readValue(q(monthDay.toString()), MonthDay.class));
            Year year = Year.from(dt);
            assertEquals(year, MAPPER.readValue(q(year.toString()), Year.class));
        }
    }

    @Test
    public void durationAndPeriod() throws Exception
    {
        for (Duration value : new Duration[] { Duration.ZERO, Duration.ofSeconds(1),
                Duration.ofMillis(1500), Duration.ofNanos(1), Duration.ofSeconds(201209663, 123_456_789),
                Duration.ofDays(400), Duration.ofSeconds(-90), Duration.ofMillis(-1) }) {
            String json = q(value.toString());
            assertEquals(json, MAPPER.writeValueAsString(value));
            assertEquals(value, MAPPER.readValue(json, Duration.class));
        }
        assertEquals(Duration.ofDays(2).plusHours(3), MAPPER.readValue(q("P2DT3H"), Duration.class));

        for (Period value : new Period[] { Period.ZERO, Period.ofDays(1), Period.of(1, 2, 3),
                Period.ofMonths(18), Period.ofYears(-1), Period.of(0, 11, 30) }) {
            String json = q(value.toString());
            assertEquals(json, MAPPER.writeValueAsString(value));
            assertEquals(value, MAPPER.readValue(json, Period.class));
        }
        assertEquals(Period.ofDays(14), MAPPER.readValue(q("P2W"), Period.class));
    }

    // Map keys are read with the same optimized handling
    @Test
    public void asMapKeys() throws Exception
    {
        final ZoneOffset offset = ZoneOffset.ofHours(1);
        final ZoneId zone = ZoneId.of("Europe/Dublin");
        for (LocalDateTime dt : DATE_TIMES) {
            _verifyKey(dt.toLocalTime(), LocalTime.class);
            _verifyKey(dt.toLocalDate(), LocalDate.class);
            _verifyKey(dt, LocalDateTime.class);
            _verifyKey(OffsetTime.of(dt.toLocalTime(), offset), OffsetTime.class);
            _verifyKey(OffsetDateTime.of(dt, offset), OffsetDateTime.class);
            _verifyKey(OffsetDateTime.of(dt, ZoneOffset.UTC), OffsetDateTime.class);
            // Zone id is not written for keys, but is accepted
            ZonedDateTime zoned = ZonedDateTime.of(dt, zone);
            String zonedStr = zoned.format(DateTimeFormatter.ISO_ZONED_DATE_TIME);
            Map<ZonedDateTime, String> zonedResult = MAPPER.readValue(
                    "{" + q(zonedStr) + ":\"value\"}",
                    MAPPER.getTypeFactory().constructMapType(Map.class, ZonedDateTime.class, String.class));
            assertEquals(Map.of(ZonedDateTime.parse(zonedStr), "value"), zonedResult);
            _verifyKey(ZonedDateTime.of(dt, offset), ZonedDateTime.class);
            _verifyKey(dt.toInstant(ZoneOffset.UTC), Instant.class);
            if (dt.getYear() <= 9999) { // sign for 5-digit years is not accepted
                _verifyKey(YearMonth.from(dt), YearMonth.class);
            }
            _verifyKey(MonthDay.from(dt), MonthDay.class);
        }
        for (Duration value : new Duration[] { Duration.ZERO, Duration.ofMillis(1500),
                Duration.ofSeconds(201209663, 123_456_789), Duration.ofSeconds(-90) }) {
            _verifyKey(value, Duration.class);
        }
        for (Period value : new Period[] { Period.ZERO, Period.of(1, 2, 3), Period.ofYears(-1) }) {
            _verifyKey(value, Period.class);
        }
    }

    private <T> void _verifyKey(T key, Class<T> keyType) throws Exception
    {
        final String json = MAPPER.writeValueAsString(Map.of(key, "value"));
        final Map<T, String> result = MAPPER.readValue(json,
                MAPPER.getTypeFactory().constructMapType(Map.class, keyType, String.class));
        assertEquals(Map.of(key, "value"), result, "JSON: " + json);
    }

    // Values are read same way when parser has no text buffer to offer (like when
    // reading from a tree), or when surrounded by white space
    @Test
    public void fromTreeAndWithWhitespace() throws Exception
    {
        final ZoneOffset offset = ZoneOffset.ofHours(1);
        for (LocalDateTime dt : DATE_TIMES) {
            for (Object value : new Object[] { dt.toLocalTime(), dt.toLocalDate(), dt,
                    OffsetTime.of(dt.toLocalTime(), offset), OffsetDateTime.of(dt, offset),
                    ZonedDateTime.of(dt, offset), dt.toInstant(ZoneOffset.UTC),
                    MonthDay.from(dt), Duration.ofSeconds(dt.getSecond(), dt.getNano()),
                    Period.of(dt.getDayOfMonth(), dt.getMonthValue(), 3) }) {
                final String json = MAPPER.writeValueAsString(value);
                assertEquals(value, MAPPER.treeToValue(MAPPER.readTree(json), value.getClass()),
                        "JSON: " + json);
                final String padded = "\" " + unq(json) + "  \"";
                assertEquals(value, MAPPER.readValue(padded, value.getClass()),
                        "JSON: " + padded);
            }
        }
    }

    private static String unq(String json) {
        return json.substring(1, json.length() - 1);
    }
}
