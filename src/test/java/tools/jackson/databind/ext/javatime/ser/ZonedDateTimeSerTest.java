/*
 * Copyright 2013 FasterXML.com
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may
 * not use this file except in compliance with the License. You may obtain
 * a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the license for the specific language governing permissions and
 * limitations under the license.
 */

package tools.jackson.databind.ext.javatime.ser;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.util.Locale;
import java.util.TimeZone;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;
import tools.jackson.databind.ext.javatime.util.DecimalUtils;

import static org.junit.jupiter.api.Assertions.*;

public class ZonedDateTimeSerTest
    extends DateTimeTestBase
{
    private static final DateTimeFormatter FORMATTER_WITHOUT_ZONEID = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private static final ZoneId Z1 = ZoneId.of("America/Chicago");

    private static final ZoneId Z2 = ZoneId.of("America/Anchorage");

    private static final ZoneId Z3 = ZoneId.of("America/Los_Angeles");

    private static final ZoneId UTC = ZoneOffset.UTC;

    private static final ZoneId DEFAULT_TZ = UTC;

    private static final ZoneId FIX_OFFSET = ZoneId.of("-08:00");

    final static class Wrapper {
        @JsonFormat(pattern="yyyy_MM_dd HH:mm:ss(Z)",
                shape=JsonFormat.Shape.STRING)
        public ZonedDateTime value;

        public Wrapper() { }
        public Wrapper(ZonedDateTime v) { value = v; }
    }

    final static class WrapperNumeric {
        @JsonFormat(pattern="yyyyMMddHHmmss",
                shape=JsonFormat.Shape.STRING,
                timezone = "UTC")
        public ZonedDateTime value;

        public WrapperNumeric() { }
        public WrapperNumeric(ZonedDateTime v) { value = v; }
    }

    private final ObjectMapper MAPPER = newMapper();
    private final ObjectReader READER = MAPPER.readerFor(ZonedDateTime.class);
    private final ObjectMapper MAPPER_WITH_DEFAULT_TZ = newMapper(TimeZone.getDefault());

    
    @Test
    public void testSerializationAsTimestamp() throws Exception
    {
        final ObjectWriter nanos = MAPPER.writer()
                .with(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .with(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS);
        final ObjectWriter millis = MAPPER.writer()
                .with(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .without(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS);

        ZonedDateTime date = ZonedDateTime.ofInstant(Instant.ofEpochSecond(0L), Z1);
        assertEquals("0.0", nanos.writeValueAsString(date));
        assertEquals("0", millis.writeValueAsString(date));

        date = ZonedDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2);
        assertEquals("123456789.183917322", nanos.writeValueAsString(date));
        assertEquals("123456789183", millis.writeValueAsString(date));

        date = ZonedDateTime.now(Z3);
        assertEquals(DecimalUtils.toDecimal(date.toEpochSecond(), date.getNano()),
                nanos.writeValueAsString(date));
        assertEquals(Long.toString(date.toInstant().toEpochMilli()), millis.writeValueAsString(date));

        // test for Issue #69: negative seconds
        date = ZonedDateTime.ofInstant(Instant.ofEpochSecond(-14159020000L, 183917322), UTC);
        assertEquals(date, MAPPER.readValue(nanos.writeValueAsString(date), ZonedDateTime.class));
    }

    @Test
    public void testSerializationAsTimestamp01NegativeSecondsWithDefaults() throws Exception
    {
        // test for Issue #69 using default mapper config
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("MMM dd yyyy HH:mm:ss.SSS zzz", Locale.ENGLISH);
        ZonedDateTime original = ZonedDateTime.parse("Apr 13 1969 05:05:38.599 UTC", dtf);
        String serialized = MAPPER.writeValueAsString(original);
        ZonedDateTime deserialized = MAPPER.readValue(serialized, ZonedDateTime.class);
        assertEquals(original.toLocalDateTime(), deserialized.toLocalDateTime());
        assertEquals(ZoneId.of("UTC").getRules(), deserialized.getZone().getRules(), "The time zone is not correct.");
    }

    @Test
    public void testSerializationAsString() throws Exception
    {
        for (ZonedDateTime date : new ZonedDateTime[] {
                ZonedDateTime.ofInstant(Instant.ofEpochSecond(0L), Z1),
                ZonedDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2),
                ZonedDateTime.now(Z3) }) {
            final ZoneId zone = date.getZone();
            assertEquals(q(FORMATTER.withZone(zone).format(date)),
                    MAPPER.writer()
                        .without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                        .writeValueAsString(date));
            // and with mapper time zone
            assertEquals(q(FORMATTER.format(date)),
                    newMapper().writer()
                        .with(TimeZone.getTimeZone(zone))
                        .without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                        .writeValueAsString(date));
        }
    }

    @Test
    public void testSerializationAsStringWithZoneId() throws Exception {
        ZonedDateTime date = ZonedDateTime.now(Z3);
        // Zone id off
        ObjectMapper mapper = newMapperBuilder()
            .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, false)
            .configure(DateTimeFeature.WRITE_DATES_WITH_ZONE_ID, false)
            .build();
        assertEquals(q(FORMATTER.withZone(Z3).format(date)),
                mapper.writeValueAsString(date));

        // ... and with mapper time zone
        String value = newMapper()
                .writer()
                .with(TimeZone.getTimeZone(Z3))
                .without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .without(DateTimeFeature.WRITE_DATES_WITH_ZONE_ID)
                .writeValueAsString(date);
        assertEquals(q(FORMATTER.format(date)), value);

        // Zone id on
        mapper = newMapperBuilder()
            .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, false)
            .configure(DateTimeFeature.WRITE_DATES_WITH_ZONE_ID, true)
            .build();
        assertEquals(q(DateTimeFormatter.ISO_ZONED_DATE_TIME.format(date)),
                mapper.writeValueAsString(date));
    }

    @Test
    public void testSerializationAsStringWithACustomFormatter() throws Exception {
        ZonedDateTime date = ZonedDateTime.now(Z3);

        // [databind#6151]: caller-provided default formatter should override
        //   `WRITE_DATES_WITH_ZONE_ID`, same as `@JsonFormat` pattern does
        ObjectMapper mapper = newMapperBuilder().addModule(
                new SimpleModule().addSerializer(new ZonedDateTimeSerializer(FORMATTER_WITHOUT_ZONEID)))
                .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, false)
                .configure(DateTimeFeature.WRITE_DATES_WITH_ZONE_ID, true)
                .build();
        assertEquals(q(FORMATTER_WITHOUT_ZONEID.format(date)),
                mapper.writeValueAsString(date));

        // ... but explicitly requested Zone Id (via `@JsonFormat`) is still appended
        mapper = newMapperBuilder().addModule(
                new SimpleModule().addSerializer(new ZonedDateTimeSerializer(FORMATTER_WITHOUT_ZONEID)))
                .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, false)
                .build();
        assertEquals(a2q("{'value':'"
                        + FORMATTER_WITHOUT_ZONEID.format(date) + "[" + date.getZone().getId() + "]'}"),
                mapper.writeValueAsString(new ZoneIdRequestedWrapper(date)));

        // With context time zone: written with the datetime of ZoneId Z2 if enabled, Z3 if not
        ObjectWriter w = mapper.writer()
                .with(TimeZone.getTimeZone(Z2))
                .without(DateTimeFeature.WRITE_DATES_WITH_ZONE_ID)
                .without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS);
        assertEquals(q(date.withZoneSameInstant(Z2).format(FORMATTER_WITHOUT_ZONEID)),
                w.with(DateTimeFeature.WRITE_DATES_WITH_CONTEXT_TIME_ZONE).writeValueAsString(date));
        assertEquals(q(date.format(FORMATTER_WITHOUT_ZONEID)),
                w.without(DateTimeFeature.WRITE_DATES_WITH_CONTEXT_TIME_ZONE).writeValueAsString(date));
    }

    static class ZoneIdRequestedWrapper {
        @JsonFormat(with = JsonFormat.Feature.WRITE_DATES_WITH_ZONE_ID)
        public ZonedDateTime value;

        public ZoneIdRequestedWrapper(ZonedDateTime v) { value = v; }
    }

    @Test
    public void testSerializationAsStringWithDefaultTimeZoneAndContextTimeZone() throws Exception {
        ZonedDateTime date = ZonedDateTime.now(Z3);
        ObjectWriter w = MAPPER.writer()
                .with(TimeZone.getTimeZone(Z2))
                .without(DateTimeFeature.WRITE_DATES_WITH_ZONE_ID)
                .without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS);

        // We expect to have the date written with the ZoneId Z2 if enabled...
        assertEquals(q(DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(date.withZoneSameInstant(Z2))),
                w.with(DateTimeFeature.WRITE_DATES_WITH_CONTEXT_TIME_ZONE).writeValueAsString(date));
        // ... and with the ZoneId Z3 if not
        assertEquals(q(DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(date)),
                w.without(DateTimeFeature.WRITE_DATES_WITH_CONTEXT_TIME_ZONE).writeValueAsString(date));
    }

    @Test
    public void testSerializationWithTypeInfo() throws Exception
    {
        final String prefix = "[\"" + ZonedDateTime.class.getName() + "\",";
        ObjectWriter w = newMapperBuilder()
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build()
                .writer()
                .with(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS);
        ZonedDateTime date = ZonedDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2);
        assertEquals(prefix + "123456789.183917322]",
                w.with(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS).writeValueAsString(date));
        assertEquals(prefix + "123456789183]",
                w.without(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS).writeValueAsString(date));

        date = ZonedDateTime.now(Z3);
        String value = mapperBuilder()
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build()
                .writeValueAsString(date);
        assertEquals(prefix + "\"" + FORMATTER.withZone(Z3).format(date) + "\"]", value);

        // and with mapper time zone
        value = newMapperBuilder()
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build()
                .writer()
                .with(TimeZone.getTimeZone(Z3))
                .writeValueAsString(date);
        assertEquals(prefix + "\"" + FORMATTER.format(date) + "\"]", value);
    }

    @Test
    public void testDeserializationAsFloat() throws Exception
    {
        _verifyWithAndWithoutTZ(ZonedDateTime.ofInstant(Instant.ofEpochSecond(0L), Z1),
                "0.000000000", r -> r);
        _verifyWithAndWithoutTZ(ZonedDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2),
                "123456789.183917322", r -> r);
        ZonedDateTime date = ZonedDateTime.now(Z3);
        _verifyWithAndWithoutTZ(date, DecimalUtils.toDecimal(date.toEpochSecond(), date.getNano()), r -> r);

        // also with per-reader TimeZone
        date = ZonedDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2);
        ZonedDateTime value = MAPPER
                .readerFor(ZonedDateTime.class)
                .with(TimeZone.getDefault())
                .readValue("123456789.183917322");
        assertIsEqual(date, value);
        assertEquals(ZoneId.systemDefault().normalized(), value.getZone(), "The time zone is not correct.");
    }

    @Test
    public void testDeserializationAsIntNanoseconds() throws Exception
    {
        final UnaryOperator<ObjectReader> nanos = r -> r.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        _verifyWithAndWithoutTZ(ZonedDateTime.ofInstant(Instant.ofEpochSecond(0L), Z1), "0", nanos);
        _verifyWithAndWithoutTZ(ZonedDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 0), Z2),
                "123456789", nanos);
        ZonedDateTime date = ZonedDateTime.now(Z3);
        date = date.minus(date.getNano(), ChronoUnit.NANOS);
        _verifyWithAndWithoutTZ(date, Long.toString(date.toEpochSecond()), nanos);
    }

    @Test
    public void testDeserializationAsIntMilliseconds() throws Exception
    {
        final UnaryOperator<ObjectReader> millis = r -> r.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        _verifyWithAndWithoutTZ(ZonedDateTime.ofInstant(Instant.ofEpochSecond(0L), Z1), "0", millis);
        _verifyWithAndWithoutTZ(ZonedDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 422000000), Z2),
                "123456789422", millis);
        ZonedDateTime date = ZonedDateTime.now(Z3);
        date = date.minus(date.getNano() - (date.get(ChronoField.MILLI_OF_SECOND) * 1_000_000L), ChronoUnit.NANOS);
        _verifyWithAndWithoutTZ(date, Long.toString(date.toInstant().toEpochMilli()), millis);
    }

    @Test
    public void testDeserializationAsString() throws Exception
    {
        for (ZonedDateTime date : new ZonedDateTime[] {
                ZonedDateTime.ofInstant(Instant.ofEpochSecond(0L), Z1),
                ZonedDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2),
                ZonedDateTime.now(Z3) }) {
            _verifyWithAndWithoutTZ(date, q(FORMATTER.format(date)),
                    r -> r.with(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE));
            // with Zone Id
            assertIsEqual(date, READER.readValue(q(DateTimeFormatter.ISO_ZONED_DATE_TIME.format(date))));
        }

        // with time zone adjustment turned off
        for (ZonedDateTime date : new ZonedDateTime[] {
                ZonedDateTime.ofInstant(Instant.ofEpochSecond(0L), FIX_OFFSET),
                ZonedDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), FIX_OFFSET),
                ZonedDateTime.now(FIX_OFFSET) }) {
            ZonedDateTime value = MAPPER_WITH_DEFAULT_TZ.readerFor(ZonedDateTime.class)
                    .without(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                    .readValue(q(FORMATTER.format(date)));
            assertIsEqual(date, value);
            assertEquals(FIX_OFFSET, value.getZone(), "The time zone is not correct.");
        }
    }

    @Test
    public void testDeserializationWithTypeInfo() throws Exception
    {
        final String prefix = "[\"" + ZonedDateTime.class.getName() + "\",";
        final ObjectReader rNoTZ = newMapperBuilder()
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build()
                .readerFor(Temporal.class);
        final ObjectReader rTZ = newMapperBuilder(TimeZone.getDefault())
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build()
                .readerFor(Temporal.class);

        _verifyTypedWithAndWithoutTZ(ZonedDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 183917322), Z2),
                rNoTZ, rTZ, prefix + "123456789.183917322]");
        _verifyTypedWithAndWithoutTZ(ZonedDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 0), Z2),
                rNoTZ.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                rTZ.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                prefix + "123456789]");
        _verifyTypedWithAndWithoutTZ(ZonedDateTime.ofInstant(Instant.ofEpochSecond(123456789L, 422000000), Z2),
                rNoTZ.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                rTZ.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                prefix + "123456789422]");
        ZonedDateTime date = ZonedDateTime.now(Z3);
        _verifyTypedWithAndWithoutTZ(date,
                rNoTZ.with(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE),
                rTZ.with(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE),
                prefix + "\"" + FORMATTER.format(date) + "\"]");

        // with time zone adjustment turned off
        date = ZonedDateTime.now(FIX_OFFSET);
        Temporal value = rTZ.without(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                .readValue(prefix + "\"" + FORMATTER.format(date) + "\"]");
        assertInstanceOf(ZonedDateTime.class, value, "The value should be an ZonedDateTime.");
        assertIsEqual(date, (ZonedDateTime) value);
        assertEquals(FIX_OFFSET, ((ZonedDateTime) value).getZone(), "The time zone is not correct.");
    }

    // Reads `json` without context time zone (expecting default UTC zone) and with
    // default time zone (expecting system default zone)
    private void _verifyWithAndWithoutTZ(ZonedDateTime expected, String json,
            UnaryOperator<ObjectReader> config) throws Exception
    {
        ZonedDateTime value = config.apply(READER).readValue(json);
        assertIsEqual(expected, value);
        assertEquals(DEFAULT_TZ, value.getZone(), "The time zone is not correct: "+json);

        value = config.apply(MAPPER_WITH_DEFAULT_TZ.readerFor(ZonedDateTime.class)).readValue(json);
        assertIsEqual(expected, value);
        assertEquals(ZoneId.systemDefault().normalized(), value.getZone(), "The time zone is not correct: "+json);
    }

    private void _verifyTypedWithAndWithoutTZ(ZonedDateTime expected,
            ObjectReader rNoTZ, ObjectReader rTZ, String json) throws Exception
    {
        Temporal value = rNoTZ.readValue(json);
        assertInstanceOf(ZonedDateTime.class, value, "The value should be an ZonedDateTime.");
        assertIsEqual(expected, (ZonedDateTime) value);
        assertEquals(DEFAULT_TZ, ((ZonedDateTime) value).getZone(), "The time zone is not correct: "+json);

        value = rTZ.readValue(json);
        assertInstanceOf(ZonedDateTime.class, value, "The value should be an ZonedDateTime.");
        assertIsEqual(expected, (ZonedDateTime) value);
        assertEquals(ZoneId.systemDefault().normalized(), ((ZonedDateTime) value).getZone(),
                "The time zone is not correct: "+json);
    }

    @Test
    public void testCustomPatternWithAnnotations() throws Exception
    {
        ZonedDateTime inputValue = ZonedDateTime.ofInstant(Instant.ofEpochSecond(0L), UTC);
        final Wrapper input = new Wrapper(inputValue);
        String json = MAPPER.writeValueAsString(input);
        assertEquals(a2q("{'value':'1970_01_01 00:00:00(+0000)'}"), json);

        Wrapper result = MAPPER.readerFor(Wrapper.class)
                .without(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                .readValue(json);
        // looks like timezone gets converted (is that correct or not?); verify just offsets for now
        assertEquals(input.value.toInstant(), result.value.toInstant());
    }

    // [modules-java#269]
    @Test
    public void testCustomPatternWithNumericTimestamp() throws Exception
    {
        String input = a2q("{'value':'3.141592653'}");

        Wrapper result = JsonMapper.builder()
            .enable(DateTimeFeature.ALWAYS_ALLOW_STRINGIFIED_DATE_TIMESTAMPS)
            .build()
            .readerFor(Wrapper.class)
            .readValue(input);

        assertEquals(Instant.ofEpochSecond(3L, 141592653L), result.value.toInstant());
    }

    @Test
    public void testNumericCustomPatternWithAnnotations() throws Exception
    {
        ZonedDateTime inputValue = ZonedDateTime.ofInstant(Instant.ofEpochSecond(0L), UTC);
        final WrapperNumeric input = new WrapperNumeric(inputValue);
        ObjectMapper m = newMapper();
        String json = m.writeValueAsString(input);
        assertEquals(a2q("{'value':'19700101000000'}"), json);

        WrapperNumeric result = m.readValue(json, WrapperNumeric.class);
        assertEquals(input.value.toInstant(), result.value.toInstant());
    }

    @Test
    public void testInstantPriorToEpochIsEqual() throws Exception
    {
        //Issue #120 test
        final Instant original = Instant.ofEpochMilli(-1);
        final String serialized = MAPPER.writeValueAsString(original);
        final Instant deserialized = MAPPER.readValue(serialized, Instant.class);
        assertEquals(original, deserialized);
    }

    public static class Pojo1 {
        @JsonFormat(shape = JsonFormat.Shape.NUMBER_INT)
        public ZonedDateTime t1 = ZonedDateTime.parse("2022-04-27T12:00:00+02:00[Europe/Paris]");

        public ZonedDateTime t2 = t1;
    }

    @Test
    public void testShapeInt() throws Exception {
        String json1 = mapperBuilder()
                .enable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build()
                .writeValueAsString(new Pojo1());
        assertEquals("{\"t1\":1651053600000,\"t2\":1651053600.000000000}", json1);
    }

    private static void assertIsEqual(ZonedDateTime expected, ZonedDateTime actual)
    {
        assertTrue(expected.isEqual(actual),
                "The value is not correct. Expected timezone-adjusted <" + expected + ">, actual <" + actual + ">.");
    }
}
