package tools.jackson.databind.ext.javatime;

import java.time.*;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link DateTimeFeature#TRUNCATE_TO_MSECS_ON_READ} and
 * {@link DateTimeFeature#TRUNCATE_TO_MSECS_ON_WRITE} features.
 */
public class TruncateToMillisecondsTest extends DatabindTestUtil
{
    private final ObjectMapper MAPPER = newJsonMapper();

    private final ObjectMapper MAPPER_TRUNCATE_WRITE = jsonMapperBuilder()
        .enable(DateTimeFeature.TRUNCATE_TO_MSECS_ON_WRITE)
        .build();

    private final ObjectMapper MAPPER_TRUNCATE_READ = jsonMapperBuilder()
        .enable(DateTimeFeature.TRUNCATE_TO_MSECS_ON_READ)
        .build();

    private final ObjectMapper MAPPER_TRUNCATE_BOTH = jsonMapperBuilder()
        .enable(DateTimeFeature.TRUNCATE_TO_MSECS_ON_WRITE)
        .enable(DateTimeFeature.TRUNCATE_TO_MSECS_ON_READ)
        .build();

    private final ObjectMapper MAPPER_WRITE_AS_TIMESTAMPS = jsonMapperBuilder()
        .enable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
        .build();

    private final ObjectMapper MAPPER_TRUNCATE_WRITE_AS_TIMESTAMPS = jsonMapperBuilder()
        .enable(DateTimeFeature.TRUNCATE_TO_MSECS_ON_WRITE)
        .enable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
        .build();

    // Serialization tests

    @Test
    public void testSerializationTruncation() throws Exception {
        // (value, full nanos, retained millis part, truncated-away part)
        Object[][] cases = {
                { Instant.parse("2023-01-15T10:30:45.123456789Z"), "123456789", "123", "456789" },
                { LocalDateTime.of(2023, 1, 15, 10, 30, 45, 123456789), "123456789", "123", "456789" },
                { LocalTime.of(10, 30, 45, 123456789), "123456789", "123", "456789" },
                { Duration.ofSeconds(123, 456789012), "456789012", "456", "789012" },
        };
        for (Object[] c : cases) {
            // Without truncation - preserves full nanoseconds
            String json1 = MAPPER.writeValueAsString(c[0]);
            assertTrue(json1.contains((String) c[1]), "Expected nanoseconds in: " + json1);

            // With truncation - only milliseconds (zeros out extra nanoseconds)
            String json2 = MAPPER_TRUNCATE_WRITE.writeValueAsString(c[0]);
            assertTrue(json2.contains((String) c[2]), "Expected milliseconds in: " + json2);
            assertFalse(json2.contains((String) c[3]), "Expected truncated value in: " + json2);
        }
    }

    @Test
    public void testDeserializationTruncation() throws Exception {
        _verifyReadTruncation(q("2023-01-15T10:30:45.123456789Z"), Instant.class,
                123456789, 123000000, Instant::getNano);
        _verifyReadTruncation(q("2023-01-15T10:30:45.123456789"), LocalDateTime.class,
                123456789, 123000000, LocalDateTime::getNano);
        _verifyReadTruncation(q("10:30:45.123456789"), LocalTime.class,
                123456789, 123000000, LocalTime::getNano);
        _verifyReadTruncation(q("PT123.456789012S"), Duration.class,
                456789012, 456000000, Duration::getNano);
    }

    private <T> void _verifyReadTruncation(String json, Class<T> type,
            int fullNanos, int truncNanos, java.util.function.ToIntFunction<T> nanos)
        throws Exception
    {
        // Without truncation - preserves full nanoseconds
        assertEquals(fullNanos, nanos.applyAsInt(MAPPER.readValue(json, type)), json);
        // With truncation - only milliseconds
        assertEquals(truncNanos, nanos.applyAsInt(MAPPER_TRUNCATE_READ.readValue(json, type)), json);
    }

    // Round-trip tests

    @Test
    public void testRoundTripWithBothFeaturesEnabled() throws Exception {
        Instant original = Instant.parse("2023-01-15T10:30:45.123456789Z");

        // Serialize with truncation
        String json = MAPPER_TRUNCATE_BOTH.writeValueAsString(original);

        // Deserialize with truncation
        Instant result = MAPPER_TRUNCATE_BOTH.readValue(json, Instant.class);

        // Result should have milliseconds only
        assertEquals(123000000, result.getNano());
        assertEquals(original.getEpochSecond(), result.getEpochSecond());
    }

    @Test
    public void testRoundTripSerializeTruncateDeserializeWithout() throws Exception {
        LocalDateTime original = LocalDateTime.of(2023, 1, 15, 10, 30, 45, 123456789);

        // Serialize with truncation
        String json = MAPPER_TRUNCATE_WRITE.writeValueAsString(original);

        // Deserialize without truncation (value is already truncated)
        LocalDateTime result = MAPPER.readValue(json, LocalDateTime.class);

        // Result should still have milliseconds only (from serialization truncation)
        assertEquals(123000000, result.getNano());
    }

    // Test with numeric timestamp format

    @Test
    public void testInstantNumericTimestampTruncation() throws Exception {
        Instant instant = Instant.parse("2023-01-15T10:30:45.123456789Z");

        // Serialize as numeric timestamp with truncation
        String json = MAPPER_TRUNCATE_WRITE_AS_TIMESTAMPS.writeValueAsString(instant);

        // The numeric value should not contain nanoseconds beyond milliseconds
        Instant result = MAPPER.readValue(json, Instant.class);
        assertTrue(result.getNano() % 1_000_000 == 0,
            "Nanoseconds should be multiple of 1,000,000: " + result.getNano());
    }

    // Test values already at millisecond precision

    @Test
    public void testAlreadyTruncatedValueRemains() throws Exception {
        // Values already at millisecond precision (or with no fraction):
        // truncation should not change them
        for (String str : new String[] { "2023-01-15T10:30:45.123Z", "2023-01-15T10:30:45Z" }) {
            Instant instant = Instant.parse(str);
            String json = MAPPER_TRUNCATE_WRITE.writeValueAsString(instant);
            assertEquals(instant, MAPPER_TRUNCATE_READ.readValue(json, Instant.class), str);
        }
    }

    @Test
    public void testNegativeDurationTruncation() throws Exception {
        // Create a negative duration: -5 seconds
        Duration duration = Duration.ofSeconds(-5);

        // Serialize with truncation (should not change since it has no fractional part)
        String json = MAPPER_TRUNCATE_WRITE.writeValueAsString(duration);

        // Deserialize with truncation
        Duration result = MAPPER_TRUNCATE_READ.readValue(json, Duration.class);

        // Should preserve the negative duration
        assertEquals(-5, result.getSeconds());
        assertEquals(0, result.getNano());

        // Test with negative duration that has fractional seconds
        Duration duration2 = Duration.ofMillis(-5123).plusNanos(456789);
        String json2 = MAPPER_TRUNCATE_WRITE.writeValueAsString(duration2);
        Duration result2 = MAPPER_TRUNCATE_READ.readValue(json2, Duration.class);

        // Should truncate to milliseconds
        assertTrue(result2.toNanos() % 1_000_000 == 0,
            "Expected millisecond precision for negative duration");
    }

    // Test independence from READ/WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS

    @Test
    public void testTruncationIndependentOfNanosecondFeature() throws Exception {
        ObjectMapper mapperNanosOff = jsonMapperBuilder()
            .disable(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
            .enable(DateTimeFeature.TRUNCATE_TO_MSECS_ON_WRITE)
            .enable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

        Instant instant = Instant.parse("2023-01-15T10:30:45.123456789Z");

        // Even with nanoseconds disabled, truncation should still occur
        String json = mapperNanosOff.writeValueAsString(instant);
        Instant result = MAPPER.readValue(json, Instant.class);

        // Result should have only millisecond precision
        assertTrue(result.getNano() % 1_000_000 == 0,
            "Expected millisecond precision: " + result.getNano());
    }

    // Test with OffsetDateTime and ZonedDateTime

    @Test
    public void testOffsetAndZonedDateTimeTruncation() throws Exception {
        OffsetDateTime odt = OffsetDateTime.parse("2023-01-15T10:30:45.123456789+01:00");
        String json = MAPPER_TRUNCATE_WRITE.writeValueAsString(odt);
        assertEquals(123000000, MAPPER_TRUNCATE_READ.readValue(json, OffsetDateTime.class).getNano());

        ZonedDateTime zdt = ZonedDateTime.parse("2023-01-15T10:30:45.123456789+01:00[Europe/Paris]");
        json = MAPPER_TRUNCATE_WRITE.writeValueAsString(zdt);
        assertEquals(123000000, MAPPER_TRUNCATE_READ.readValue(json, ZonedDateTime.class).getNano());
    }
}
