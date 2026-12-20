package tools.jackson.databind.ext.javatime.ser;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.Temporal;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;
import tools.jackson.databind.ext.javatime.util.DecimalUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class OffsetDateTimeSerTest
    extends DateTimeTestBase
{
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private static final ZoneId Z1 = ZoneId.of("America/Chicago");

    private static final ZoneId Z2 = ZoneId.of("America/Anchorage");

    private static final ZoneId Z3 = ZoneId.of("America/Los_Angeles");

    static class Wrapper {
        @JsonFormat(
                pattern="yyyy_MM_dd'T'HH:mm:ssZ",
                shape=JsonFormat.Shape.STRING)
        public OffsetDateTime value;

        public Wrapper() { }
        public Wrapper(OffsetDateTime v) { value = v; }
    }

    private ObjectMapper MAPPER = newMapper();

    @Test
    public void testSerializationAsTimestamp() throws Exception
    {
        final ObjectWriter nanos = MAPPER.writer()
                .with(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .with(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS);
        final ObjectWriter millis = MAPPER.writer()
                .with(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .without(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS);

        OffsetDateTime date = OffsetDateTime.ofInstant(Instant.ofEpochSecond(0L), Z1);
        assertEquals("0.0", nanos.writeValueAsString(date));
        assertEquals("0", millis.writeValueAsString(date));

        date = OffsetDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2);
        assertEquals("123456789.183917322", nanos.writeValueAsString(date));
        assertEquals("123456789183", millis.writeValueAsString(date));

        date = OffsetDateTime.now(Z3);
        assertEquals(DecimalUtils.toDecimal(date.toEpochSecond(), date.getNano()),
                nanos.writeValueAsString(date));
        assertEquals(Long.toString(date.toInstant().toEpochMilli()), millis.writeValueAsString(date));
    }

    @Test
    public void testSerializationAsString() throws Exception
    {
        final ZoneId[] zones = { Z1, Z2, Z3 };
        final OffsetDateTime[] dates = {
                OffsetDateTime.ofInstant(Instant.ofEpochSecond(0L), Z1),
                OffsetDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2),
                OffsetDateTime.now(Z3) };
        for (int i = 0; i < dates.length; ++i) {
            final OffsetDateTime date = dates[i];
            assertEquals(q(FORMATTER.withZone(zones[i]).format(date)),
                    MAPPER.writer()
                        .without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                        .writeValueAsString(date));
            // and with mapper time zone
            assertEquals(q(FORMATTER.format(date)),
                    newMapper().writer()
                        .with(TimeZone.getTimeZone(zones[i]))
                        .without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                        .writeValueAsString(date));
        }
    }

    // [modules-java#254]
    @Test
    public void testSerializationWithJsonFormat() throws Exception
    {
        OffsetDateTime t1 = OffsetDateTime.parse("2022-04-27T12:00:00+02:00");
        Wrapper input = new Wrapper(t1);

        // pattern="yyyy_MM_dd'T'HH:mm:ssZ"
        assertEquals(a2q("{'value':'2022_04_27T12:00:00+0200'}"),
                MAPPER.writeValueAsString(input));
 
        ObjectMapper m = mapperBuilder().withConfigOverride(OffsetDateTime.class,
                cfg -> cfg.setFormat(JsonFormat.Value.forPattern("yyyy.MM.dd'x'HH:mm:ss")))
            .build();
        assertEquals(a2q("'2022.04.27x12:00:00'"), m.writeValueAsString(t1));
    }
    
    @Test
    public void testSerializationWithTypeInfo() throws Exception
    {
        final String prefix = "[\"" + OffsetDateTime.class.getName() + "\",";
        OffsetDateTime date = OffsetDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2);
        String value = newMapperBuilder()
                .enable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .enable(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build()
                .writeValueAsString(date);
        assertEquals(prefix + "123456789.183917322]", value);

        value = newMapperBuilder()
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .enable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .build()
                .writeValueAsString(date);
        assertEquals(prefix + "123456789183]", value);

        date = OffsetDateTime.now(Z3);
        value = newMapperBuilder()
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, false)
                .build()
                .writeValueAsString(date);
        assertEquals(prefix + "\"" + FORMATTER.withZone(Z3).format(date) + "\"]", value);

        // and with mapper time zone
        value = newMapperBuilder()
            .addMixIn(Temporal.class, MockObjectConfiguration.class)
            .build()
            .writer()
            .with(TimeZone.getTimeZone(Z3))
            .without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .writeValueAsString(date);
        assertEquals(prefix + "\"" + FORMATTER.format(date) + "\"]", value);
    }

    @Test
    public void testSerializationAsStringWithDefaultTimeZoneAndContextTimeZone() throws Exception {
        final ObjectWriter w = MAPPER.writer()
                .with(TimeZone.getTimeZone(Z2))
                .without(DateTimeFeature.WRITE_DATES_WITH_ZONE_ID)
                .without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS);

        // We expect to have the date written with the ZoneId Z2 if enabled...
        OffsetDateTime date = OffsetDateTime.now(Z3);
        assertEquals(q(FORMATTER.format(date.atZoneSameInstant(Z2))),
                w.with(DateTimeFeature.WRITE_DATES_WITH_CONTEXT_TIME_ZONE).writeValueAsString(date));

        // ... and with the ZoneId Z3 if not
        ZonedDateTime zdt = ZonedDateTime.now(Z3);
        assertEquals(q(FORMATTER.format(zdt)),
                w.without(DateTimeFeature.WRITE_DATES_WITH_CONTEXT_TIME_ZONE).writeValueAsString(zdt));
    }

    static class Pojo1 {
        @JsonFormat(shape = JsonFormat.Shape.NUMBER_INT)
        public OffsetDateTime t1 = OffsetDateTime.parse("2022-04-27T12:00:00+02:00");
        public OffsetDateTime t2 = t1;
    }

    @Test
    public void testShapeInt() throws Exception {
        String json1 = MAPPER.writer()
                .with(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .writeValueAsString(new Pojo1());
        assertEquals("{\"t1\":1651053600000,\"t2\":1651053600.000000000}", json1);
    }
}
