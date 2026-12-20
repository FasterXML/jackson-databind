package tools.jackson.databind.ext.javatime.key;

import java.time.*;
import java.util.Map;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Round-trip tests for java.time types used as {@link Map} keys
 * (both key serialization and key deserialization).
 */
public class DateTimeAsKeyTest extends DateTimeTestBase
{
    private final ObjectMapper MAPPER = newMapper();

    @Test
    public void durationAndPeriodKeys() throws Exception {
        _verifyKey(Duration.ofMinutes(13).plusSeconds(37).plusNanos(120 * 1000 * 1000L), "PT13M37.12S");
        _verifyKey(Period.of(0, 0, 0), "P0D");
        _verifyKey(Period.of(3, 1, 4), "P3Y1M4D");
    }

    @Test
    public void instantKeys() throws Exception {
        _verifyKey(Instant.ofEpochMilli(0), "1970-01-01T00:00:00Z");
        _verifyKey(Instant.ofEpochSecond(1426325213L, 590000000L), "2015-03-14T09:26:53.590Z");
    }

    @Test
    public void localKeys() throws Exception {
        _verifyKey(LocalDate.of(2015, 3, 14), "2015-03-14");
        // Current serializer is LocalDateTime.toString(), which omits seconds if it can
        _verifyKey(LocalDateTime.ofEpochSecond(0, 0, ZoneOffset.UTC), "1970-01-01T00:00");
        _verifyKey(LocalDateTime.of(2015, 3, 14, 9, 26, 53, 590 * 1000 * 1000), "2015-03-14T09:26:53.590");
        // Seconds are omitted if possible
        _verifyKey(LocalTime.ofSecondOfDay(0), "00:00");
        _verifyKey(LocalTime.of(3, 14, 15, 920 * 1000 * 1000), "03:14:15.920");
    }

    @Test
    public void partialDateKeys() throws Exception {
        _verifyKey(MonthDay.of(3, 14), "--03-14");
        _verifyKey(YearMonth.of(3141, 5), "3141-05");
    }

    @Test
    public void offsetKeys() throws Exception {
        _verifyKey(OffsetDateTime.ofInstant(Instant.ofEpochSecond(0), ZoneOffset.UTC), "1970-01-01T00:00Z");
        _verifyKey(OffsetDateTime.of(2015, 3, 14, 9, 26, 53, 590 * 1000 * 1000, ZoneOffset.UTC),
                "2015-03-14T09:26:53.590Z");
        _verifyKey(OffsetDateTime.of(2015, 3, 14, 9, 26, 53, 590 * 1000 * 1000, ZoneOffset.ofHours(6)),
                "2015-03-14T09:26:53.590+06:00");
        _verifyKey(OffsetTime.of(0, 0, 0, 0, ZoneOffset.UTC), "00:00Z");
        _verifyKey(OffsetTime.of(3, 14, 15, 920 * 1000 * 1000, ZoneOffset.UTC), "03:14:15.920Z");
        _verifyKey(OffsetTime.of(3, 14, 15, 920 * 1000 * 1000, ZoneOffset.ofHours(6)), "03:14:15.920+06:00");
    }

    @Test
    public void zoneKeys() throws Exception {
        _verifyKey(ZoneId.class, ZoneId.of("UTC"), "UTC");
        _verifyKey(ZoneId.class, ZoneId.of("+06:00"), "+06:00");
        _verifyKey(ZoneId.class, ZoneId.of("Europe/London"), "Europe/London");
        _verifyKey(ZoneOffset.UTC, "Z");
        _verifyKey(ZoneOffset.ofHours(6), "+06:00");
    }

    private void _verifyKey(Object key, String keyString) throws Exception {
        _verifyKey(key.getClass(), key, keyString);
    }

    private void _verifyKey(Class<?> keyType, Object key, String keyString) throws Exception {
        final String json = mapAsString(keyString, "test");
        assertEquals(json, MAPPER.writeValueAsString(asMap(key, "test")),
                "Serialization of key "+key);
        JavaType mapType = MAPPER.getTypeFactory().constructMapType(Map.class, keyType, String.class);
        assertEquals(asMap(key, "test"), MAPPER.readValue(json, mapType),
                "Deserialization of key '"+keyString+"' as "+keyType.getSimpleName());
    }
}
