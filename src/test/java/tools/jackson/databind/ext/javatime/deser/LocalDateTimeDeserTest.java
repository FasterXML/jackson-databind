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

package tools.jackson.databind.ext.javatime.deser;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.temporal.Temporal;
import java.util.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonFormat.Feature;
import com.fasterxml.jackson.annotation.OptBoolean;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;

import tools.jackson.databind.*;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.deser.DeserializationProblemHandler;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

public class LocalDateTimeDeserTest
    extends DateTimeTestBase
{
    private final static ObjectMapper MAPPER = newMapper();
    private final static ObjectReader READER = MAPPER.readerFor(LocalDateTime.class);

    private final static ObjectMapper STRICT_MAPPER = mapperBuilder()
        .withConfigOverride(LocalDateTime.class,
                c -> c.setFormat(JsonFormat.Value.forLeniency(false)))
        .build();

    private final ObjectReader READER_USING_TIME_ZONE = JsonMapper.builder()
        .enable(DateTimeFeature.USE_TIME_ZONE_FOR_LENIENT_DATE_PARSING)
        .build()
        .readerFor(LocalDateTime.class);


    final static class StrictWrapper {
        @JsonFormat(pattern="yyyy-MM-dd HH:mm",
                lenient = OptBoolean.FALSE)
        public LocalDateTime value;

        public StrictWrapper() { }
        public StrictWrapper(LocalDateTime v) { value = v; }
    }

    final static class StrictWrapperWithYearOfEra {
        @JsonFormat(pattern="yyyy-MM-dd HH:mm G",
                lenient = OptBoolean.FALSE)
        public LocalDateTime value;

        public StrictWrapperWithYearOfEra() { }
        public StrictWrapperWithYearOfEra(LocalDateTime v) { value = v; }
    }

    final static class StrictWrapperWithYearWithoutEra {
        @JsonFormat(pattern="uuuu-MM-dd HH:mm",
                lenient = OptBoolean.FALSE)
        public LocalDateTime value;

        public StrictWrapperWithYearWithoutEra() { }
        public StrictWrapperWithYearWithoutEra(LocalDateTime v) { value = v; }
    }

    static class WrapperWithReadTimestampsAsNanosDisabled {
        @JsonFormat(
            without=Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public LocalDateTime value;

        public WrapperWithReadTimestampsAsNanosDisabled() { }
        public WrapperWithReadTimestampsAsNanosDisabled(LocalDateTime v) { value = v; }
    }

    static class WrapperWithReadTimestampsAsNanosEnabled {
        @JsonFormat(
            with=Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public LocalDateTime value;

        public WrapperWithReadTimestampsAsNanosEnabled() { }
        public WrapperWithReadTimestampsAsNanosEnabled(LocalDateTime v) { value = v; }
    }

    /*
    /**********************************************************
    /* Tests for deserializing from int array
    /**********************************************************
     */

    @Test
    public void testDeserializationAsTimestamp() throws Exception
    {
        assertEquals(LocalDateTime.of(1986, Month.JANUARY, 17, 15, 43),
                READER.readValue("[1986,1,17,15,43]"));
        assertEquals(LocalDateTime.of(2013, Month.AUGUST, 21, 9, 22, 57),
                READER.readValue("[2013,8,21,9,22,57]"));

        ObjectReader r = READER.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        assertEquals(LocalDateTime.of(2013, Month.AUGUST, 21, 9, 22, 0, 57),
                r.readValue("[2013,8,21,9,22,0,57]"));
        assertEquals(LocalDateTime.of(2005, Month.NOVEMBER, 5, 22, 31, 5, 829837),
                r.readValue("[2005,11,5,22,31,5,829837]"));

        r = READER.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        assertEquals(LocalDateTime.of(2013, Month.AUGUST, 21, 9, 22, 0, 57000000),
                r.readValue("[2013,8,21,9,22,0,57]"));
        // values beyond millis taken as nanos
        assertEquals(LocalDateTime.of(2005, Month.NOVEMBER, 5, 22, 31, 5, 829837),
                r.readValue("[2005,11,5,22,31,5,829837]"));
        assertEquals(LocalDateTime.of(2005, Month.NOVEMBER, 5, 22, 31, 5, 829000000),
                r.readValue("[2005,11,5,22,31,5,829]"));

        // and via per-property `@JsonFormat` overrides
        WrapperWithReadTimestampsAsNanosEnabled actual = MAPPER
                .readerFor(WrapperWithReadTimestampsAsNanosEnabled.class)
                .readValue(a2q("{'value':[2013,8,21,9,22,0,57]}"));
        assertEquals(LocalDateTime.of(2013, Month.AUGUST, 21, 9, 22, 0, 57), actual.value);

        r = MAPPER.readerFor(WrapperWithReadTimestampsAsNanosDisabled.class);
        WrapperWithReadTimestampsAsNanosDisabled actual2 = r.readValue(a2q("{'value':[2013,8,21,9,22,0,57]}"));
        assertEquals(LocalDateTime.of(2013, Month.AUGUST, 21, 9, 22, 0, 57000000), actual2.value);
        actual2 = r.readValue(a2q("{'value':[2013,8,21,9,22,0,4257]}"));
        assertEquals(LocalDateTime.of(2013, Month.AUGUST, 21, 9, 22, 0, 4257), actual2.value);
    }

    /*
    /**********************************************************
    /* Tests for deserializing from textual representation
    /**********************************************************
     */
    
    @Test
    public void testDeserializationAsString()
    {
        for (LocalDateTime exp : new LocalDateTime[] {
                LocalDateTime.of(1986, Month.JANUARY, 17, 15, 43),
                LocalDateTime.of(2013, Month.AUGUST, 21, 9, 22, 57),
                LocalDateTime.of(2005, Month.NOVEMBER, 5, 22, 31, 5, 829837) }) {
            assertEquals(exp, READER.readValue(q(exp.toString())));
        }
        assertEquals(LocalDateTime.of(2000, Month.JANUARY, 1, 12, 0),
                READER.readValue(q("2000-01-01T12:00")),
                "The value is not correct.");
    }

    /*
    /**********************************************************
    /* Tests for deserializing from textual representation,
    /* fail cases, leniency checking
    /**********************************************************
     */

    // [modules-java#94]: "Z" offset MAY be allowed, requires leniency
    @Test
    public void testAllowZuluIfLenient()
    {
        final LocalDateTime EXP = LocalDateTime.of(2020, Month.OCTOBER, 22, 4, 16, 20, 504000000);
        final String input = q("2020-10-22T04:16:20.504Z");
        final ObjectReader r = MAPPER.readerFor(LocalDateTime.class);

        // First, defaults:
        assertEquals(EXP, r.readValue(input), "The value is not correct.");

        // but ensure that global timezone setting doesn't matter
        LocalDateTime value = r.with(TimeZone.getTimeZone(Z_CHICAGO))
                .readValue(input);
        assertEquals(EXP, value, "The value is not correct.");

        value = r.with(TimeZone.getTimeZone(Z_BUDAPEST))
                .readValue(input);
        assertEquals(EXP, value, "The value is not correct.");
    }

    @ParameterizedTest
    @CsvSource({
        "UTC,             2020-10-22T04:16:20.504Z, 2020-10-22T04:16:20.504",
        "Europe/Budapest, 2020-10-22T04:16:20.504Z, 2020-10-22T06:16:20.504",
        "Europe/Budapest, 2020-10-25T00:16:20.504Z, 2020-10-25T02:16:20.504",
        "Europe/Budapest, 2020-10-25T01:16:20.504Z, 2020-10-25T02:16:20.504",
        "America/Chicago, 2020-10-22T04:16:20.504Z, 2020-10-21T23:16:20.504",
        "America/Chicago, 2020-11-01T06:16:20.504Z, 2020-11-01T01:16:20.504",
        "America/Chicago, 2020-11-01T07:16:20.504Z, 2020-11-01T01:16:20.504"
    })
    public void testUseTimeZoneForZuluIfEnabled(TimeZone zone, String string, LocalDateTime expected) throws Exception
    {
        ObjectReader reader = READER_USING_TIME_ZONE.with(zone);
        LocalDateTime value = reader.readValue(q(string));
        assertEquals(expected, value);
    }

    // [modules-java#94]: "Z" offset not allowed if strict mode
    @Test
    public void testFailOnZuluIfStrict()
    {
        try {
            STRICT_MAPPER.readValue(q("2020-10-22T00:16:20.504Z"), LocalDateTime.class);
            fail("Should not pass");
        } catch (InvalidFormatException e) {
            verifyException(e, "Cannot deserialize value of type ");
            verifyException(e, "Should not contain offset when 'strict' mode");
        }
    }

    @Test
    public void testBadDeserializationAsString01()
    {
        try {
            READER.readValue(q("notalocaldatetime"));
            fail("expected fail");
        } catch (InvalidFormatException e) {
            verifyException(e, "Cannot deserialize value of type");
            verifyException(e, "from String \"");
        }
    }

    /*
    /**********************************************************
    /* Tests for empty string handling
    /**********************************************************
     */

    @Test
    public void testDeserializeNullAndEmptyString() throws Exception
    {
        verifyLenientNullAndEmptyString(LocalDateTime.class);
        MismatchedInputException e = verifyStrictNullAndEmptyString(STRICT_MAPPER, LocalDateTime.class);
        verifyException(e, "Cannot deserialize instance of `java.time.LocalDateTime` out of ");
    }

    /*
    /**********************************************************
    /* Tests for alternate array handling
    /**********************************************************
     */

    @Test
    public void testDeserializationAsArray() throws Throwable
    {
        // disabled by default
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> READER.readValue("[\"2000-01-01T12:00\"]"));
        verifyException(e, "Unexpected token (VALUE_STRING) within Array");
        // empty array works even without the feature enabled
        assertNull(READER.readValue("[]"));

        // but may be enabled
        LocalDateTime value = READER
                .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .readValue("[\"2000-01-01T12:00\"]");
        assertEquals(LocalDateTime.of(2000, 1, 1, 12, 0, 0, 0), value);
        assertNull(READER
               .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
               .with(DeserializationFeature.ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT)
               .readValue("[]"));
    }

    // [databind#6650]
    @Test
    public void testNegativeFractionInArray() throws Exception
    {
        ObjectReader r = READER.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        // valid millisecond fraction still converts
        assertEquals(LocalDateTime.of(2020, 1, 1, 0, 0, 0, 400_000_000),
                r.readValue("[2020,1,1,0,0,0,400]"));
        // negative fraction must be rejected, not overflow into a valid nano value
        assertThrows(MismatchedInputException.class,
                () -> r.readValue("[2020,1,1,0,0,0,-4000]"));
        assertThrows(MismatchedInputException.class,
                () -> r.readValue("[2020,1,1,0,0,0,-1]"));
    }

    /*
    /**********************************************************
    /* Tests for polymorphic handling
    /**********************************************************
     */
    
    @Test
    public void testDeserializationWithTypeInfo() throws Exception
    {
        final String prefix = "[\"" + LocalDateTime.class.getName() + "\",";
        final ObjectReader r = newMapperBuilder()
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build()
                .readerFor(Temporal.class);
        LocalDateTime time = LocalDateTime.of(2005, Month.NOVEMBER, 5, 22, 31, 5, 829837);
        _verifyTyped(time, r.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                prefix + "[2005,11,5,22,31,5,829837]]");
        _verifyTyped(LocalDateTime.of(2005, Month.NOVEMBER, 5, 22, 31, 5, 422000000),
                r.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                prefix + "[2005,11,5,22,31,5,422]]");
        _verifyTyped(time, r, prefix + "\"" + time.toString() + "\"]");
    }

    private void _verifyTyped(LocalDateTime exp, ObjectReader r, String json) throws Exception
    {
        Temporal value = r.readValue(json);
        assertInstanceOf(LocalDateTime.class, value, json);
        assertEquals(exp, value, json);
    }

    /*
    /**********************************************************
    /* Tests for `DeserialiazationProblemHandler` usage
    /**********************************************************
     */
    
    @Test
    public void testDateTimeExceptionIsHandled() throws Throwable
    {
        LocalDateTime now = LocalDateTime.now();
        DeserializationProblemHandler handler = new DeserializationProblemHandler() {
            @Override
            public Object handleWeirdStringValue(DeserializationContext ctxt, Class<?> targetType,
                   String valueToConvert, String failureMsg) {
                if (LocalDateTime.class == targetType) {
                    if ("now".equals(valueToConvert)) {
                        return now;
                    }
                }
                return NOT_HANDLED;
            }
        };
        ObjectMapper handledMapper = mapperBuilder().addHandler(handler).build();
        assertEquals(now, handledMapper.readValue(q("now"), LocalDateTime.class));
    }

    @Test
    public void testUnexpectedTokenIsHandled() throws Throwable
    {
        LocalDateTime now = LocalDateTime.now();
        DeserializationProblemHandler handler = new DeserializationProblemHandler() {
            @Override
            public Object handleUnexpectedToken(DeserializationContext ctxt, JavaType targetType,
                   JsonToken t, JsonParser p, String failureMsg) {
                if (targetType.hasRawClass(LocalDateTime.class)) {
                    if (t.isBoolean()) {
                        return now;
                    }
                }
                return NOT_HANDLED;
            }
        };
        ObjectMapper handledMapper = mapperBuilder().addHandler(handler).build();
        assertEquals(now, handledMapper.readValue("true", LocalDateTime.class));
    }
    
    /*
    /**********************************************************
    /* Tests for specific reported issues
    /**********************************************************
     */

    // [datatype-jrs310#54]
    @Test
    public void testDeserializeToDate() throws Exception
    {
        ObjectMapper m = newMapperBuilder()
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();
        String localDateTimeJson = m.writeValueAsString(LocalDateTime.of(1999,10,12,13,45,5));
        assertEquals("\"1999-10-12T13:45:05\"", localDateTimeJson);
        Date date = m.readValue(localDateTimeJson,Date.class);
        assertNotNull(date);
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal.setTimeInMillis(date.getTime());
        assertEquals(1999, cal.get(Calendar.YEAR));
        assertEquals(12, cal.get(Calendar.DAY_OF_MONTH));
        assertEquals(13, cal.get(Calendar.HOUR_OF_DAY));
        assertEquals(45, cal.get(Calendar.MINUTE));
        assertEquals(5, cal.get(Calendar.SECOND));
    }

    // [modules-java8#47]: should indicate why timestamp won't work
    @Test
    public void testDeserilizeFromSimpleTimestamp() throws Exception
    {
        ObjectReader r = MAPPER.readerFor(LocalDateTime.class);
        LocalDateTime value;
        try {
            value = r.readValue("1235");
            fail("Should not succeed, instead got: "+value);
        } catch (MismatchedInputException e) {
            verifyException(e, "raw timestamp (1235) not allowed for `java.time.LocalDateTime`");
        }
    }

    /*
    /**********************************************************************
    /* Case-insensitive tests
    /**********************************************************************
     */

    // [modules-java8#80]: handle case-insensitive date/time
    @Test
    public void testDeserializationCaseInsensitiveEnabledOnValue() throws Throwable
    {
        final ObjectMapper mapper = newMapperBuilder()
                .withConfigOverride(LocalDateTime.class, o -> o.setFormat(JsonFormat.Value
                        .forPattern("dd-MMM-yyyy HH:mm")
                        .withFeature(Feature.ACCEPT_CASE_INSENSITIVE_VALUES)))
                .build();
        ObjectReader reader = mapper.readerFor(LocalDateTime.class);
        String[] jsons = new String[] {"'01-Jan-2000 13:14'","'01-JAN-2000 13:14'", "'01-jan-2000 13:14'"};
        for(String json : jsons) {
            expectSuccess(reader, LocalDateTime.of(2000, Month.JANUARY, 1, 13, 14), json);
        }
    }

    @Test
    public void testDeserializationCaseInsensitiveEnabled() throws Throwable
    {
        final ObjectMapper mapper = newMapperBuilder()
                .configure(MapperFeature.ACCEPT_CASE_INSENSITIVE_VALUES, true)
                .withConfigOverride(LocalDateTime.class, o -> o.setFormat(
                        JsonFormat.Value.forPattern("dd-MMM-yyyy HH:mm")))
                .build();
        ObjectReader reader = mapper.readerFor(LocalDateTime.class);
        String[] jsons = new String[] {"'01-Jan-2000 13:45'","'01-JAN-2000 13:45'", "'01-jan-2000 13:45'"};
        for(String json : jsons) {
            expectSuccess(reader, LocalDateTime.of(2000, Month.JANUARY, 1, 13, 45), json);
        }
    }

    @Test
    public void testDeserializationCaseInsensitiveDisabled() throws Throwable
    {
        ObjectReader reader = newMapperBuilder()
                .configure(MapperFeature.ACCEPT_CASE_INSENSITIVE_VALUES, false)
                .withConfigOverride(LocalDateTime.class, o -> o.setFormat(
                        JsonFormat.Value.forPattern("dd-MMM-yyyy HH:mm")))
                .build()
                .readerFor(LocalDateTime.class);
        expectSuccess(reader, LocalDateTime.of(2000, Month.JANUARY, 1, 13, 45),
                q("01-Jan-2000 13:45"));

        // and with invalid date
        final ObjectReader reader2 = newMapperBuilder()
                .configure(MapperFeature.ACCEPT_CASE_INSENSITIVE_VALUES, false)
                .withConfigOverride(LocalDateTime.class, o -> o.setFormat(
                        JsonFormat.Value.forPattern("dd-MMM-yyyy")))
                .build()
                .readerFor(LocalDateTime.class);
        for (String json : new String[] {"'01-JAN-2000'", "'01-jan-2000'"}) {
            MismatchedInputException e = assertThrows(MismatchedInputException.class,
                    () -> reader2.readValue(a2q(json)), json);
            verifyException(e, "Failed to deserialize `java.time.LocalDateTime` (with format");
        }
    }

    /*
    /**********************************************************************
    /* Strict JsonFormat tests
    /**********************************************************************
     */

    // [modules-java8#148]: handle strict deserializaiton for date/time
    @Test
    public void testStrictCustomFormat() throws Exception
    {
        assertThrows(InvalidFormatException.class,
            () -> MAPPER.readValue("{\"value\":\"2019-11-30 15:45\"}", StrictWrapper.class));

        // with year-of-era
        for (String value : new String[] { "2019-11-30 15:45", "2019-11-31 15:45 AD",
                "2019-11-30 25:45 AD", "2019-11-31 25:45 AD" }) {
            assertThrows(InvalidFormatException.class,
                    () -> MAPPER.readValue(a2q("{'value':'"+value+"'}"), StrictWrapperWithYearOfEra.class),
                    value);
        }
        StrictWrapperWithYearOfEra w = MAPPER.readValue("{\"value\":\"2019-11-30 20:45 AD\"}",
                StrictWrapperWithYearOfEra.class);
        assertEquals(LocalDateTime.of(2019, 11, 30, 20, 45), w.value);

        // with year, without era
        for (String value : new String[] { "2019-11-30 15:45 AD", "2019-11-30 25:45",
                "2019-11-31 15:45", "2019-11-31 25:45" }) {
            assertThrows(InvalidFormatException.class,
                    () -> MAPPER.readValue(a2q("{'value':'"+value+"'}"), StrictWrapperWithYearWithoutEra.class),
                    value);
        }
        StrictWrapperWithYearWithoutEra w2 = MAPPER.readValue("{\"value\":\"2019-11-30 20:45\"}",
                StrictWrapperWithYearWithoutEra.class);
        assertEquals(LocalDateTime.of(2019, 11, 30, 20, 45), w2.value);
    }

    // [datatype-jsr310#124] Issue serializing and deserializing LocalDateTime.MAX and LocalDateTime.MIN
    @Test
    public void testDeserializationOfLocalDateTimeMax() throws Exception
    {
        ObjectMapper enabledMapper = mapperBuilder()
                .enable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS).build();
        _testLocalDateTimeRoundTrip(enabledMapper, LocalDateTime.MAX);
        _testLocalDateTimeRoundTrip(enabledMapper, LocalDateTime.MIN);

        ObjectMapper disabledMapper = mapperBuilder()
                .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS).build();
        _testLocalDateTimeRoundTrip(disabledMapper, LocalDateTime.MAX);
        _testLocalDateTimeRoundTrip(disabledMapper, LocalDateTime.MIN);
    }

    private void _testLocalDateTimeRoundTrip(ObjectMapper mapper, LocalDateTime localDateTime)
        throws Exception
    {
        String ser = mapper.writeValueAsString(localDateTime);
        LocalDateTime result = mapper.readValue(ser, LocalDateTime.class);
        assertEquals(localDateTime, result);
    }

    private void expectSuccess(ObjectReader reader, Object exp, String json) throws IOException {
        final LocalDateTime value = reader.readValue(a2q(json));
        assertNotNull(value, "The value should not be null.");
        assertEquals(exp,  value, "The value is not correct.");
    }
}
