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

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.Temporal;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonFormat.Feature;
import com.fasterxml.jackson.annotation.OptBoolean;


import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;

import static org.junit.jupiter.api.Assertions.*;

public class LocalTimeDeserTest extends DateTimeTestBase
{
    private final ObjectMapper MAPPER = newMapper();
    private final ObjectReader READER = MAPPER.readerFor(LocalTime.class);


    final static class StrictWrapper {
        @JsonFormat(pattern="HH:mm", lenient = OptBoolean.FALSE)
        public LocalTime value;

        public StrictWrapper() { }
        public StrictWrapper(LocalTime v) { value = v; }
    }

    static class WrapperWithReadTimestampsAsNanosDisabled {
        @JsonFormat(
            without=Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public LocalTime value;

        public WrapperWithReadTimestampsAsNanosDisabled() { }
        public WrapperWithReadTimestampsAsNanosDisabled(LocalTime v) { value = v; }
    }

    static class WrapperWithReadTimestampsAsNanosEnabled {
        @JsonFormat(
            with=Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public LocalTime value;

        public WrapperWithReadTimestampsAsNanosEnabled() { }
        public WrapperWithReadTimestampsAsNanosEnabled(LocalTime v) { value = v; }
    }

    @Test
    public void testDeserializationAsTimestamp() throws Exception
    {
        assertEquals(LocalTime.of(15, 43), READER.readValue("[15,43]"));
        assertEquals(LocalTime.of(9, 22, 57), READER.readValue("[9,22,57]"));

        ObjectReader r = READER.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        assertEquals(LocalTime.of(9, 22, 0, 57), r.readValue("[9,22,0,57]"));
        assertEquals(LocalTime.of(22, 31, 5, 829837), r.readValue("[22,31,5,829837]"));

        r = READER.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        assertEquals(LocalTime.of(9, 22, 0, 57000000), r.readValue("[9,22,0,57]"));
        // values beyond millis taken as nanos
        assertEquals(LocalTime.of(22, 31, 5, 829837), r.readValue("[22,31,5,829837]"));
        assertEquals(LocalTime.of(22, 31, 5, 829000000), r.readValue("[22,31,5,829]"));

        // and via per-property `@JsonFormat` overrides
        WrapperWithReadTimestampsAsNanosEnabled actual = newMapper()
                .readerFor(WrapperWithReadTimestampsAsNanosEnabled.class)
                .readValue(a2q("{'value':[9,22,0,57]}"));
        assertEquals(LocalTime.of(9, 22, 0, 57), actual.value);

        r = newMapper().readerFor(WrapperWithReadTimestampsAsNanosDisabled.class);
        WrapperWithReadTimestampsAsNanosDisabled actual2 = r.readValue(a2q("{'value':[9,22,0,57]}"));
        assertEquals(LocalTime.of(9, 22, 0, 57000000), actual2.value);
        actual2 = r.readValue(a2q("{'value':[9,22,0,4257]}"));
        assertEquals(LocalTime.of(9, 22, 0, 4257), actual2.value);
    }

    @Test
    public void testDeserializationFromString() throws Exception
    {
        LocalTime time = LocalTime.of(15, 43);
        LocalTime value = READER.readValue('"' + time.toString() + '"');
        assertEquals(time, value, "The value is not correct.");

        expectSuccess(LocalTime.of(12, 0), "'12:00'");

        time = LocalTime.of(9, 22, 57);
        value = READER.readValue('"' + time.toString() + '"');
        assertEquals(time, value, "The value is not correct.");

        time = LocalTime.of(22, 31, 5, 829837);
        value = READER.readValue('"' + time.toString() + '"');
        assertEquals(time, value, "The value is not correct.");
    }

    @Test
    public void testBadDeserializationFromString() throws Throwable
    {
        try {
            READER.readValue(q("notalocaltime"));
            fail("Should nae pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "Cannot deserialize value of type `java.time.LocalTime` from String");
        }
    }

    @Test
    public void testDeserializationAsArray() throws Throwable
    {
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> READER.readValue(a2q("['12:00']")));
        verifyException(e, "Unexpected token (VALUE_STRING) within Array");

        // 25-Jul-2017, tatu: Why does it work? Is it supposed to?
        // works even without the feature enabled
        assertNull(READER.readValue("[]"));

        // but may be enabled
        LocalTime value = READER
               .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
               .readValue(a2q("['12:00']"));
        expect(LocalTime.of(12, 0), value);
        assertNull(READER
                .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS,
                        DeserializationFeature.ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT)
                .readValue(a2q("[]")));
    }

    @Test
    public void testDeserializationWithTypeInfo() throws Exception
    {
        final String prefix = "[\"" + LocalTime.class.getName() + "\",";
        final ObjectReader r = newMapperBuilder()
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build()
                .readerFor(Temporal.class);
        LocalTime time = LocalTime.of(22, 31, 5, 829837);
        _verifyTyped(time, r.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                prefix + "[22,31,5,829837]]");
        _verifyTyped(LocalTime.of(22, 31, 5, 422000000),
                r.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                prefix + "[22,31,5,422]]");
        _verifyTyped(time, r, prefix + "\"" + time.toString() + "\"]");
    }

    private void _verifyTyped(LocalTime exp, ObjectReader r, String json) throws Exception
    {
        Temporal value = r.readValue(json);
        assertInstanceOf(LocalTime.class, value, json);
        assertEquals(exp, value, json);
    }

    /*
    /**********************************************************
    /* Tests for empty string handling
    /**********************************************************
     */

    @Test
    public void testDeserializeNullAndEmptyString() throws Exception
    {
        verifyLenientNullAndEmptyString(LocalTime.class);
        verifyStrictNullAndEmptyString(LocalTime.class);
    }

    /*
    /**********************************************************************
    /* Strict JsonFormat tests
    /**********************************************************************
     */

    // [modules-java8#148]: handle strict deserializaiton for date/time

    @Test
    public void testStrictCustomFormatInvalidTime() throws Exception
    {
        assertThrows(InvalidFormatException.class,
                () -> /*StrictWrapper w =*/ MAPPER.readValue("{\"value\":\"25:45\"}", StrictWrapper.class));
    }

    /*
    /**********************************************************************
    /* Tests for optimized parsing of default (ISO-8601) format
    /**********************************************************************
     */

    // Optimized parsing must produce same results as `DateTimeFormatter.ISO_LOCAL_TIME`
    @Test
    public void defaultFormatMatchesIsoLocalTime() throws Exception
    {
        for (String str : new String[] {
                "00:00", "23:59", "10:15",
                "00:00:00", "23:59:59", "10:15:30",
                "10:15:30.1", "10:15:30.12", "10:15:30.123", "10:15:30.1234",
                "10:15:30.12345", "10:15:30.123456", "10:15:30.1234567",
                "10:15:30.12345678", "10:15:30.123456789",
                "10:15:30.000000001", "10:15:30.0", "10:15:30.000", "10:15:30.500",
                "23:59:59.999999999",
                // not handled by optimized parsing, but accepted by the formatter
                "10:15:30."
        }) {
            assertEquals(LocalTime.parse(str, DateTimeFormatter.ISO_LOCAL_TIME),
                    READER.readValue(q(str)), "Input: " + str);
        }
    }

    @Test
    public void defaultFormatArrayOfTimes() throws Exception
    {
        LocalTime[] exp = new LocalTime[1000];
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < exp.length; ++i) {
            // spread over the day, with 0, 3, 6 and 9 digit fractions
            long nanos = switch (i % 4) {
                case 0 -> 0L;
                case 1 -> (i * 7919L % 1_000) * 1_000_000L;
                case 2 -> (i * 7919L % 1_000_000) * 1_000L;
                default -> i * 104_729L % 1_000_000_000;
            };
            exp[i] = LocalTime.ofNanoOfDay((i * 86L) * 1_000_000_000L + nanos);
            if (i > 0) {
                json.append(',');
            }
            json.append('"').append(exp[i]).append('"');
        }
        json.append(']');
        assertArrayEquals(exp, MAPPER.readValue(json.toString(), LocalTime[].class));
    }

    // Input not handled by optimized parsing must still be rejected
    @Test
    public void defaultFormatInvalidTimes() throws Exception
    {
        for (String str : new String[] {
                "24:00", "10:60", "10:15:60", "1:15", "10:5", "10-15", "10:15-30",
                "10:15:3", "10:15:30,5", "10:15:30.1234567890",
                "10:15:30.12x", "1x:15", "10:1x", "10:15:3x", "10:15:30Z", "abcde",
                // non-ASCII digits
                "\u0661\u0660:15"
        }) {
            try {
                READER.readValue(q(str));
                fail("Should not pass for input: " + str);
            } catch (InvalidFormatException e) {
                verifyException(e, "Cannot deserialize value of type `java.time.LocalTime`");
            }
        }
    }

    // Date-time value still accepted with default format
    @Test
    public void defaultFormatFromDateTime() throws Exception
    {
        assertEquals(LocalTime.of(10, 15, 30, 123_000_000),
                READER.readValue(q("2000-01-01T10:15:30.123")));
    }

    private void expectSuccess(Object exp, String aposJson) throws Exception {
        final LocalTime value = READER.readValue(a2q(aposJson));
        expect(exp, value);
    }

    private static void expect(Object exp, Object value) {
        assertEquals(exp, value, "The value is not correct.");
    }
}
