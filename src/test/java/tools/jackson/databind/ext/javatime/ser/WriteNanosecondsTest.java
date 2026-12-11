package tools.jackson.databind.ext.javatime.ser;

import java.time.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;

import static org.assertj.core.api.Assertions.assertThat;

public class WriteNanosecondsTest extends DateTimeTestBase
{
    public static final ZoneId UTC = ZoneId.of("UTC");

    // 05-Feb-2025, tatu: Use Jackson 2.x defaults wrt as-timestamps
    //   serialization
    private final static ObjectMapper MAPPER = mapperBuilder()
            .enable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    public static class DummyClass<T> {
        @JsonFormat(with = JsonFormat.Feature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
        private final T nanoseconds;

        @JsonFormat(without = JsonFormat.Feature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
        private final T notNanoseconds;

        DummyClass(T t) {
            this.nanoseconds = t;
            this.notNanoseconds = t;
        }
    }

    @Test
    public void testSerializeWithAndWithoutNanoseconds() throws Exception {
        _verify(MAPPER.writer().with(DateTimeFeature.WRITE_DURATIONS_AS_TIMESTAMPS),
                Duration.ZERO, "0.0", "0");
        _verify(MAPPER.writer(), Instant.EPOCH, "0.0", "0");
        // Nanos will only be written if it's non-zero
        _verify(MAPPER.writer(), LocalDateTime.of(1970, 1, 1, 0, 0, 0, 1),
                "[1970,1,1,0,0,0,1]", "[1970,1,1,0,0,0,0]");
        _verify(MAPPER.writer(), LocalTime.of(0, 0, 0, 1), "[0,0,0,1]", "[0,0,0,0]");
        _verify(MAPPER.writer(), OffsetDateTime.ofInstant(Instant.EPOCH, UTC), "0.0", "0");
        _verify(MAPPER.writer(), OffsetTime.of(0, 0, 0, 1, ZoneOffset.UTC),
                "[0,0,0,1,\"Z\"]", "[0,0,0,0,\"Z\"]");
        _verify(MAPPER.writer(), ZonedDateTime.ofInstant(Instant.EPOCH, UTC), "0.0", "0");
    }

    private void _verify(ObjectWriter w, Object value, String nanos, String notNanos) throws Exception {
        String json = w.writeValueAsString(new DummyClass<>(value));
        assertThat(json).contains("\"nanoseconds\":" + nanos);
        assertThat(json).contains("\"notNanoseconds\":" + notNanos);
    }
}
