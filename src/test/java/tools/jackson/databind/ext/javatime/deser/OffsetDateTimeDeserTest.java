package tools.jackson.databind.ext.javatime.deser;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.util.Arrays;
import java.util.TimeZone;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonFormat.Feature;


import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;
import tools.jackson.databind.ext.javatime.util.DecimalUtils;

import static org.junit.jupiter.api.Assertions.*;

public class OffsetDateTimeDeserTest
    extends DateTimeTestBase
{
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private static final ZoneId Z1 = ZoneId.of("America/Chicago");

    private static final ZoneId Z2 = ZoneId.of("America/Anchorage");

    private static final ZoneId Z3 = ZoneId.of("America/Los_Angeles");

    final static class Wrapper {
        @JsonFormat(
                pattern="yyyy_MM_dd'T'HH:mm:ssZ",
                shape=JsonFormat.Shape.STRING)
        public OffsetDateTime value;

        public Wrapper() { }
        public Wrapper(OffsetDateTime v) { value = v; }
    }

    static class WrapperWithReadTimestampsAsNanosDisabled {
        @JsonFormat(
            without=Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public OffsetDateTime value;

        public WrapperWithReadTimestampsAsNanosDisabled() { }
        public WrapperWithReadTimestampsAsNanosDisabled(OffsetDateTime v) { value = v; }
    }

    static class WrapperWithReadTimestampsAsNanosEnabled {
        @JsonFormat(
            with=Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public OffsetDateTime value;

        public WrapperWithReadTimestampsAsNanosEnabled() { }
        public WrapperWithReadTimestampsAsNanosEnabled(OffsetDateTime v) { value = v; }
    }

    private final ObjectMapper MAPPER = newMapper();
    private final ObjectMapper MAPPER_DEFAULT_TZ = newMapper(TimeZone.getDefault());

    @Test
    public void testDeserializationAsFloat() throws Exception
    {
        OffsetDateTime date = OffsetDateTime.ofInstant(Instant.ofEpochSecond(0L), Z1);
        _verifyWithAndWithoutTZ(date, "0.000000000", r -> r);
        date = OffsetDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2);
        _verifyWithAndWithoutTZ(date, "123456789.183917322", r -> r);
        date = OffsetDateTime.now(Z3);
        _verifyWithAndWithoutTZ(date, DecimalUtils.toDecimal(date.toEpochSecond(), date.getNano()), r -> r);

        // also with per-reader TimeZone
        date = OffsetDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2);
        OffsetDateTime value = MAPPER.readerFor(OffsetDateTime.class)
                .with(TimeZone.getDefault())
                .readValue("123456789.183917322");
        assertIsEqual(date, value);
        assertEquals(getDefaultOffset(date), value.getOffset(), "The time zone is not correct.");
    }

    @Test
    public void testDeserializationAsIntNanoseconds() throws Exception
    {
        final UnaryOperator<ObjectReader> nanos = r -> r.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        _verifyWithAndWithoutTZ(OffsetDateTime.ofInstant(Instant.ofEpochSecond(0L), Z1), "0", nanos);
        _verifyWithAndWithoutTZ(OffsetDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 0), Z2),
                "123456789", nanos);
        OffsetDateTime date = OffsetDateTime.now(Z3);
        date = date.minus(date.getNano(), ChronoUnit.NANOS);
        _verifyWithAndWithoutTZ(date, Long.toString(date.toEpochSecond()), nanos);

        // also with per-reader TimeZone
        date = OffsetDateTime.ofInstant(Instant.ofEpochSecond(0L), Z1);
        OffsetDateTime value = MAPPER.readerFor(OffsetDateTime.class)
                .with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .with(TimeZone.getDefault())
                .readValue("0");
        assertIsEqual(date, value);
        assertEquals(getDefaultOffset(date), value.getOffset(), "The time zone is not correct.");

        // and via per-property `@JsonFormat` override
        date = OffsetDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 0), Z1);
        _verifyWrapperWithAndWithoutTZ(date, a2q("{'value':123456789}"),
                WrapperWithReadTimestampsAsNanosEnabled.class, w -> w.value);
    }

    @Test
    public void testDeserializationAsIntMilliseconds() throws Exception
    {
        final UnaryOperator<ObjectReader> millis = r -> r.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        _verifyWithAndWithoutTZ(OffsetDateTime.ofInstant(Instant.ofEpochSecond(0L), Z1), "0", millis);
        _verifyWithAndWithoutTZ(OffsetDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 422000000), Z2),
                "123456789422", millis);
        OffsetDateTime date = OffsetDateTime.now(Z3);
        date = date.minus(date.getNano() - (date.get(ChronoField.MILLI_OF_SECOND) * 1_000_000L), ChronoUnit.NANOS);
        _verifyWithAndWithoutTZ(date, Long.toString(date.toInstant().toEpochMilli()), millis);

        // and via per-property `@JsonFormat` override
        date = OffsetDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 422000000), Z1);
        _verifyWrapperWithAndWithoutTZ(date, a2q("{'value':123456789422}"),
                WrapperWithReadTimestampsAsNanosDisabled.class, w -> w.value);
    }

    @Test
    public void testDeserializationAsString() throws Exception
    {
        final ZoneId[] zones = { Z1, Z2, Z3 };
        final OffsetDateTime[] dates = {
                OffsetDateTime.ofInstant(Instant.ofEpochSecond(0L), Z1),
                OffsetDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2),
                OffsetDateTime.now(Z3) };
        for (int i = 0; i < dates.length; ++i) {
            final OffsetDateTime date = dates[i];
            final ZoneId zone = zones[i];
            final String json = '"' + FORMATTER.format(date) + '"';
            _verifyWithAndWithoutTZ(date, json,
                    r -> r.with(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE));

            // with time zone adjustment turned off
            OffsetDateTime value = MAPPER_DEFAULT_TZ.readerFor(OffsetDateTime.class)
                    .without(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                    .readValue(json);
            assertIsEqual(date, value);
            assertEquals(getOffset(value, zone), value.getOffset(), "The time zone is not correct: "+json);

            // and colonless offset
            value = MAPPER.readerFor(OffsetDateTime.class)
                    .without(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                    .readValue('"' + offsetWithoutColon(FORMATTER.format(date)) + '"');
            assertIsEqual(date, value);
            assertEquals(getOffset(value, zone), value.getOffset(), "The time zone is not correct: "+json);
        }
    }

    @Test
    public void testDeserializationWithTypeInfo() throws Exception
    {
        final String prefix = "[\"" + OffsetDateTime.class.getName() + "\",";
        final ObjectReader rNoTZ = newMapperBuilder()
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build()
                .readerFor(Temporal.class);
        final ObjectReader rTZ = newMapperBuilder(TimeZone.getDefault())
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build()
                .readerFor(Temporal.class);

        _verifyTypedWithAndWithoutTZ(OffsetDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2),
                rNoTZ, rTZ, prefix + "123456789.183917322]");
        _verifyTypedWithAndWithoutTZ(OffsetDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 0), Z2),
                rNoTZ.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                rTZ.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                prefix + "123456789]");
        _verifyTypedWithAndWithoutTZ(OffsetDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 422000000), Z2),
                rNoTZ.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                rTZ.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                prefix + "123456789422]");
        OffsetDateTime date = OffsetDateTime.now(Z3);
        final String json = prefix + "\"" + FORMATTER.format(date) + "\"]";
        _verifyTypedWithAndWithoutTZ(date,
                rNoTZ.with(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE),
                rTZ.with(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE),
                json);

        // with time zone adjustment turned off
        Temporal value = rTZ.without(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                .readValue(json);
        assertInstanceOf(OffsetDateTime.class, value, "The value should be an OffsetDateTime.");
        OffsetDateTime cast = (OffsetDateTime) value;
        assertIsEqual(date, cast);
        assertEquals(getOffset(cast, Z3), cast.getOffset(), "The time zone is not correct.");
    }

    // Reads `json` without context time zone (expecting UTC offset) and with
    // default time zone (expecting default offset)
    private void _verifyWithAndWithoutTZ(OffsetDateTime expected, String json,
            UnaryOperator<ObjectReader> config) throws Exception
    {
        OffsetDateTime value = config.apply(MAPPER.readerFor(OffsetDateTime.class)).readValue(json);
        assertIsEqual(expected, value);
        assertEquals(ZoneOffset.UTC, value.getOffset(), "The time zone is not correct: "+json);

        value = config.apply(MAPPER_DEFAULT_TZ.readerFor(OffsetDateTime.class)).readValue(json);
        assertIsEqual(expected, value);
        assertEquals(getDefaultOffset(expected), value.getOffset(), "The time zone is not correct: "+json);
    }

    private <W> void _verifyWrapperWithAndWithoutTZ(OffsetDateTime expected, String json,
            Class<W> wrapperType, Function<W, OffsetDateTime> accessor) throws Exception
    {
        OffsetDateTime value = accessor.apply(newMapper().readValue(json, wrapperType));
        assertNotNull(value, "The actual value should not be null.");
        assertIsEqual(expected, value);
        assertEquals(ZoneOffset.UTC, value.getOffset(), "The time zone is not correct.");

        value = accessor.apply(mapperBuilder()
                .defaultTimeZone(TimeZone.getDefault())
                .build()
                .readValue(json, wrapperType));
        assertNotNull(value, "The actual value should not be null.");
        assertIsEqual(expected, value);
        assertEquals(getDefaultOffset(expected), value.getOffset(), "The time zone is not correct.");
    }

    private void _verifyTypedWithAndWithoutTZ(OffsetDateTime expected,
            ObjectReader rNoTZ, ObjectReader rTZ, String json) throws Exception
    {
        Temporal value = rNoTZ.readValue(json);
        assertInstanceOf(OffsetDateTime.class, value, "The value should be an OffsetDateTime.");
        assertIsEqual(expected, (OffsetDateTime) value);
        assertEquals(ZoneOffset.UTC, ((OffsetDateTime) value).getOffset(), "The time zone is not correct: "+json);

        value = rTZ.readValue(json);
        assertInstanceOf(OffsetDateTime.class, value, "The value should be an OffsetDateTime.");
        assertIsEqual(expected, (OffsetDateTime) value);
        assertEquals(getDefaultOffset(expected), ((OffsetDateTime) value).getOffset(),
                "The time zone is not correct: "+json);
    }

    @Test
    public void testCustomPatternWithAnnotations() throws Exception
    {
        OffsetDateTime inputValue = OffsetDateTime.ofInstant(Instant.ofEpochSecond(0L), UTC);
        final Wrapper input = new Wrapper(inputValue);
        String json = MAPPER.writeValueAsString(input);
        assertEquals(a2q("{'value':'1970_01_01T00:00:00+0000'}"), json);

        Wrapper result = MAPPER.readValue(json, Wrapper.class);
        assertEquals(input.value, result.value);
    }

    // [datatype-jsr310#79]
    @Test
    public void testRoundTripOfOffsetDateTimeAndJavaUtilDate() throws Exception
    {
        Instant givenInstant = LocalDate.of(2016, 1, 1).atStartOfDay().atZone(ZoneOffset.UTC).toInstant();

        String json = MAPPER.writer()
                .without(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .writeValueAsString(java.util.Date.from(givenInstant));
        OffsetDateTime actual = MAPPER.readerFor(OffsetDateTime.class)
                .without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .readValue(json);
        assertEquals(givenInstant.atOffset(ZoneOffset.UTC), actual);
    }

    /*
    /**********************************************************
    /* Tests for empty string handling
    /**********************************************************
     */

    @Test
    public void testDeserializeNullAndEmptyString() throws Exception
    {
        verifyLenientNullAndEmptyString(OffsetDateTime.class);
        verifyStrictNullAndEmptyString(OffsetDateTime.class);
    }

    // [module-java8#166]
    @Test
    public void testDeserializationNoAdjustIfMINOrMAX() throws Exception
    {
        ObjectMapper m = mapperBuilder()
                .enable(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                .defaultTimeZone(TimeZone.getTimeZone(Z1))
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build();
        for (OffsetDateTime date : new OffsetDateTime[] { OffsetDateTime.MIN, OffsetDateTime.MAX }) {
            Temporal value = m.readValue(
                    "[\"" + OffsetDateTime.class.getName() + "\",\"" + FORMATTER.format(date) + "\"]", Temporal.class
            );
            assertInstanceOf(OffsetDateTime.class, value, "The value should be an OffsetDateTime.");
            OffsetDateTime actualValue = (OffsetDateTime) value;
            assertIsEqual(date, actualValue);
            assertEquals(date.getOffset(), actualValue.getOffset());
        }
    }

    // [jackson-modules-java8#308] Can't deserialize OffsetDateTime.MIN: Invalid value for EpochDay
    @Test
    public void testOffsetDateTimeMinOrMax() throws Exception
    {
        _testOffsetDateTimeMinOrMax(OffsetDateTime.MIN);
        _testOffsetDateTimeMinOrMax(OffsetDateTime.MAX);
    }

    @Test
    public void OffsetDateTime_with_offset_can_be_deserialized() throws Exception {
        ObjectReader r = MAPPER.readerFor(OffsetDateTime.class)
                .without(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE);

        String base = "2015-07-24T12:23:34.184";
        for (String offset : Arrays.asList("+00", "-00")) {
            String time = base + offset;
            if (!System.getProperty("java.version").startsWith("1.8")) {
                // JDK 8 cannot parse hour offsets without minutes
                assertIsEqual(OffsetDateTime.parse("2015-07-24T12:23:34.184Z"), r.readValue('"' + time + '"'));
            }
            assertIsEqual(OffsetDateTime.parse("2015-07-24T12:23:34.184Z"), r.readValue('"' + time + "00" + '"'));
            assertIsEqual(OffsetDateTime.parse("2015-07-24T12:23:34.184Z"), r.readValue('"' + time + ":00" + '"'));
            assertIsEqual(OffsetDateTime.parse("2015-07-24T12:23:34.184" + offset + ":30"), r.readValue('"' + time + "30" + '"'));
            assertIsEqual(OffsetDateTime.parse("2015-07-24T12:23:34.184" + offset + ":30"), r.readValue('"' + time + ":30" + '"'));
        }

        for (String prefix : Arrays.asList("-", "+")) {
            for (String hours : Arrays.asList("00", "01", "02", "03", "11", "12")) {
                String time = base + prefix + hours;
                OffsetDateTime expectedHour = OffsetDateTime.parse(time + ":00");
                if (!System.getProperty("java.version").startsWith("1.8")) {
                    // JDK 8 cannot parse hour offsets without minutes
                    assertIsEqual(expectedHour, r.readValue('"' + time + '"'));
                }
                assertIsEqual(expectedHour, r.readValue('"' + time + "00" + '"'));
                assertIsEqual(expectedHour, r.readValue('"' + time + ":00" + '"'));
                assertIsEqual(OffsetDateTime.parse(time + ":30"), r.readValue('"' + time + "30" + '"'));
                assertIsEqual(OffsetDateTime.parse(time + ":30"), r.readValue('"' + time + ":30" + '"'));
            }
        }
    }

    // [databind#6736]
    @Test
    public void adjustsOffsetAcrossDstTransitions() {
        ObjectReader r = readerForNewYork();

        assertEquals(OffsetDateTime.parse("2024-11-03T00:30:00-04:00"),
                r.readValue("\"2024-11-03T04:30:00Z\""));
        assertEquals(OffsetDateTime.parse("2024-03-10T01:30:00-05:00"),
                r.readValue("\"2024-03-10T06:30:00Z\""));
    }

    // [databind#6736]
    @Test
    public void preservesOffsetWhenAdjustmentDisabled() {
        ObjectReader r = readerForNewYork()
                .without(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE);

        assertEquals(OffsetDateTime.parse("2024-11-03T04:30:00Z"),
                r.readValue("\"2024-11-03T04:30:00Z\""));
    }

    private ObjectReader readerForNewYork() {
        return MAPPER.readerFor(OffsetDateTime.class)
                .with(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                .with(TimeZone.getTimeZone("America/New_York"));
    }

    private void _testOffsetDateTimeMinOrMax(OffsetDateTime offsetDateTime)
        throws Exception
    {
        String ser = MAPPER.writeValueAsString(offsetDateTime);
        OffsetDateTime result = MAPPER.readValue(ser, OffsetDateTime.class);
        assertIsEqual(offsetDateTime, result);
    }

    private static void assertIsEqual(OffsetDateTime expected, OffsetDateTime actual)
    {
        assertTrue(expected.isEqual(actual),
                "The value is not correct. Expected timezone-adjusted <" + expected + ">, actual <" + actual + ">.");
    }

    private static ZoneOffset getDefaultOffset(OffsetDateTime date)
    {
        return getOffset(date, ZoneId.systemDefault());
    }

    private static ZoneOffset getOffset(OffsetDateTime date, ZoneId zone)
    {
        return zone.getRules().getOffset(date.toInstant());
    }

    private static String offsetWithoutColon(String string){
        return new StringBuilder(string).deleteCharAt(string.lastIndexOf(":")).toString();
    }
}
