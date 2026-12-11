package tools.jackson.databind.ext.javatime.ser;

import java.time.Duration;
import java.time.temporal.TemporalAmount;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;

import static org.junit.jupiter.api.Assertions.*;

public class DurationSerTest extends DateTimeTestBase
{
    private final ObjectWriter WRITER = newMapper().writer();

    // [datetime#224]
    static class MyDto224 {
        @JsonFormat(pattern = "MINUTES"
              // Work-around from issue:
//              , without = JsonFormat.Feature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        @JsonProperty("mins")
        final Duration duration;

        public MyDto224(Duration d) { duration = d; }

        public Duration getDuration() { return duration; }
    }

    // [datetime#282]
    static class Bean282 {
        @JsonFormat(pattern = "SECONDS")
        public Duration duration;

        public Bean282(Duration d) { duration = d; }
    }

    @Test
    public void testSerializationAsTimestampNanoseconds() throws Exception
    {
        ObjectWriter w = WRITER
                .with(DateTimeFeature.WRITE_DURATIONS_AS_TIMESTAMPS)
                .with(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS);
        assertEquals("60"+NO_NANOSECS_SUFFIX, w.writeValueAsString(Duration.ofSeconds(60L, 0)));
        assertEquals("13498.000008374", w.writeValueAsString(Duration.ofSeconds(13498L, 8374)));

        // [modules-java8#165]
        // 20-Oct-2020, tatu: Very weird, but "use nanoseconds" actually results
        //   in unit being seconds, with fractions (with nanosec precision)
        assertEquals("0.001000000", w.writeValueAsString(Duration.ofMillis(1L)));
        assertEquals("-0.001000000", w.writeValueAsString(Duration.ofMillis(-1L)));
    }

    @Test
    public void testSerializationAsTimestampMilliseconds() throws Exception
    {
        final ObjectWriter w = WRITER
                .with(DateTimeFeature.WRITE_DURATIONS_AS_TIMESTAMPS)
                .without(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS);
        assertEquals("45000", w.writeValueAsString(Duration.ofSeconds(45L, 0)));
        // and with negative value too
        assertEquals("-32000", w.writeValueAsString(Duration.ofSeconds(-32L, 0)));
        assertEquals("13498000", w.writeValueAsString(Duration.ofSeconds(13498L, 8374)));
        assertEquals("13498837", w.writeValueAsString(Duration.ofSeconds(13498L, 837481723)));
    }

    @Test
    public void testSerializationAsString() throws Exception
    {
        ObjectWriter w = WRITER.without(DateTimeFeature.WRITE_DURATIONS_AS_TIMESTAMPS);
        for (Duration duration : new Duration[] { Duration.ofSeconds(60L, 0), Duration.ofSeconds(13498L, 8374) }) {
            assertEquals(q(duration.toString()), w.writeValueAsString(duration));
        }
    }

    @Test
    public void testSerializationWithTypeInfo() throws Exception
    {
        final String prefix = "[\"" + Duration.class.getName() + "\",";
        ObjectMapper mapper = newMapperBuilder()
                .addMixIn(TemporalAmount.class, MockObjectConfiguration.class)
                .enable(DateTimeFeature.WRITE_DURATIONS_AS_TIMESTAMPS)
                .enable(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .build();
        assertEquals(prefix + "13498.000008374]",
                mapper.writeValueAsString(Duration.ofSeconds(13498L, 8374)));

        mapper = newMapperBuilder()
                .addMixIn(TemporalAmount.class, MockObjectConfiguration.class)
                .enable(DateTimeFeature.WRITE_DURATIONS_AS_TIMESTAMPS)
                .disable(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .build();
        assertEquals(prefix + "13498837]",
                mapper.writeValueAsString(Duration.ofSeconds(13498L, 837481723)));

        mapper = newMapperBuilder()
                .addMixIn(TemporalAmount.class, MockObjectConfiguration.class)
                .disable(DateTimeFeature.WRITE_DURATIONS_AS_TIMESTAMPS)
                .build();
        Duration duration = Duration.ofSeconds(13498L, 8374);
        assertEquals(prefix + "\"" + duration.toString() + "\"]", mapper.writeValueAsString(duration));
    }

    /*
    /**********************************************************
    /* Tests for custom patterns (modules-java8#189)
    /**********************************************************
     */

    @Test
    public void shouldSerializeInUnit_whenSetAsPattern() throws Exception
    {
        // (pattern, value, expected); including discarding of fractions
        Object[][] cases = {
                { "NANOS", Duration.ofHours(1), "3600000000000" },
                { "MICROS", Duration.ofMillis(1), "1000" },
                { "MICROS", Duration.ofNanos(1500), "1" },
                { "MILLIS", Duration.ofSeconds(1), "1000" },
                { "MILLIS", Duration.ofNanos(1500000), "1" },
                { "SECONDS", Duration.ofMinutes(1), "60" },
                { "SECONDS", Duration.ofMillis(1500), "1" },
                { "MINUTES", Duration.ofHours(1), "60" },
                { "MINUTES", Duration.ofSeconds(90), "1" },
                { "HOURS", Duration.ofDays(1), "24" },
                { "HOURS", Duration.ofMinutes(90), "1" },
                { "HALF_DAYS", Duration.ofDays(1), "2" },
                { "DAYS", Duration.ofHours(30), "1" },
                { "DAYS", Duration.ofDays(1), "1" },
                { "DAYS", Duration.ofHours(36), "1" },
        };
        for (Object[] c : cases) {
            ObjectMapper mapper = _mapperForPatternOverride((String) c[0]);
            assertEquals(c[2], mapper.writeValueAsString(c[1]), c[0] + " / " + c[1]);
        }
    }

    protected ObjectMapper _mapperForPatternOverride(String pattern) {
        ObjectMapper mapper = mapperBuilder()
                .withConfigOverride(Duration.class,
                        cfg -> cfg.setFormat(JsonFormat.Value.forPattern(pattern)))
                .enable(DateTimeFeature.WRITE_DURATIONS_AS_TIMESTAMPS)
                .disable(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .build();
        return mapper;
    }

    // [datetime#224], [datetime#282]
    @Test
    public void testDurationFormatOverride() throws Exception
    {
        ObjectWriter w = WRITER.with(DateTimeFeature.WRITE_DURATIONS_AS_TIMESTAMPS);
        assertEquals(a2q("{'mins':120}"), w.writeValueAsString(new MyDto224(Duration.ofHours(2))));
        assertEquals(a2q("{'duration':"+Long.MIN_VALUE+"}"),
                w.writeValueAsString(new Bean282(Duration.ofSeconds(Long.MIN_VALUE))));
    }
}
