package tools.jackson.databind.ext.javatime.deser;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAccessor;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.module.SimpleModule;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests to verify that custom {@code parsedToValue} converter of an
 * {@link InstantDeserializer} sub-class is used even when the formatter is one of
 * standard ones (that is, that optimized parsing is not used).
 */
public class InstantDeserializerCustomConverterTest extends DateTimeTestBase
{
    static class CustomDeserializer<T extends Temporal> extends InstantDeserializer<T>
    {
        CustomDeserializer(InstantDeserializer<T> base, Class<T> type,
                DateTimeFormatter formatter, Function<TemporalAccessor, T> parsedToValue)
        {
            super(type, formatter, parsedToValue,
                    base.fromMilliseconds, base.fromNanoseconds, base.adjust,
                    base.replaceZeroOffsetAsZ, false, false);
        }
    }

    // Explicit leniency so that deserializer gets re-constructed via `withLeniency()`,
    // as plain `InstantDeserializer`
    static class LenientBean {
        @JsonFormat(lenient = OptBoolean.TRUE)
        public Instant instant;
        @JsonFormat(lenient = OptBoolean.TRUE)
        public OffsetDateTime offset;
        @JsonFormat(lenient = OptBoolean.TRUE)
        public ZonedDateTime zoned;
    }

    private final static String INPUT = "2026-12-02T10:15:30+01:00";
    private final static String INPUT_INSTANT = "2026-12-02T09:15:30Z";

    // Converters chosen so that results differ from those of standard ones
    private final static Instant EXP_INSTANT = Instant.parse("2026-12-02T09:15:31Z");
    private final static OffsetDateTime EXP_OFFSET = OffsetDateTime.parse("2026-12-02T09:15:30Z");
    private final static ZonedDateTime EXP_ZONED = EXP_OFFSET.atZoneSameInstant(ZoneOffset.UTC);

    private final ObjectMapper MAPPER = mapperBuilder()
            .disable(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
            .addModule(new SimpleModule()
                .addDeserializer(Instant.class, new CustomDeserializer<>(
                        InstantDeserializer.INSTANT, Instant.class,
                        DateTimeFormatter.ISO_INSTANT,
                        t -> Instant.from(t).plusSeconds(1)))
                .addDeserializer(OffsetDateTime.class, new CustomDeserializer<>(
                        InstantDeserializer.OFFSET_DATE_TIME, OffsetDateTime.class,
                        DateTimeFormatter.ISO_OFFSET_DATE_TIME,
                        t -> OffsetDateTime.from(t).withOffsetSameInstant(ZoneOffset.UTC)))
                .addDeserializer(ZonedDateTime.class, new CustomDeserializer<>(
                        InstantDeserializer.ZONED_DATE_TIME, ZonedDateTime.class,
                        DateTimeFormatter.ISO_ZONED_DATE_TIME,
                        t -> ZonedDateTime.from(t).withZoneSameInstant(ZoneOffset.UTC))))
            .build();

    @Test
    public void customConverterForInstant() throws Exception {
        assertEquals(EXP_INSTANT, MAPPER.readValue(q(INPUT_INSTANT), Instant.class));
    }

    @Test
    public void customConverterForOffsetDateTime() throws Exception {
        assertEquals(EXP_OFFSET, MAPPER.readValue(q(INPUT), OffsetDateTime.class));
    }

    @Test
    public void customConverterForZonedDateTime() throws Exception {
        assertEquals(EXP_ZONED, MAPPER.readValue(q(INPUT), ZonedDateTime.class));
    }

    @Test
    public void customConverterRetainedWithLeniency() throws Exception {
        final LenientBean result = MAPPER.readValue("""
                { "instant": "%s", "offset": "%s", "zoned": "%s" }
                """.formatted(INPUT_INSTANT, INPUT, INPUT), LenientBean.class);
        assertEquals(EXP_INSTANT, result.instant);
        assertEquals(EXP_OFFSET, result.offset);
        assertEquals(EXP_ZONED, result.zoned);
    }
}
