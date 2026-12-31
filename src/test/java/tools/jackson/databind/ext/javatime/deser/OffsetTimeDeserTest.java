package tools.jackson.databind.ext.javatime.deser;

import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.time.temporal.Temporal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonFormat.Feature;
import com.fasterxml.jackson.annotation.OptBoolean;


import tools.jackson.databind.DatabindException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

public class OffsetTimeDeserTest extends DateTimeTestBase
{


    // for [datatype-jsr310#45]
    static class  Pojo45s {
        public String name;
        public List<Pojo45> objects;
    }

    static class Pojo45 {
        public java.time.LocalDate partDate;
        public java.time.OffsetTime starttime;
        public java.time.OffsetTime endtime;
        public String comments;
    }

    static class WrapperWithReadTimestampsAsNanosDisabled {
        @JsonFormat(
            without=Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public OffsetTime value;

        public WrapperWithReadTimestampsAsNanosDisabled() { }
        public WrapperWithReadTimestampsAsNanosDisabled(OffsetTime v) { value = v; }
    }

    static class WrapperWithReadTimestampsAsNanosEnabled {
        @JsonFormat(
            with=Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public OffsetTime value;

        public WrapperWithReadTimestampsAsNanosEnabled() { }
        public WrapperWithReadTimestampsAsNanosEnabled(OffsetTime v) { value = v; }
    }

    // For testing custom format (covers withDateFormat)
    static class WrapperWithCustomPattern {
        @JsonFormat(pattern = "HH:mm:ssXXX")
        public OffsetTime value;

        public WrapperWithCustomPattern() { }
        public WrapperWithCustomPattern(OffsetTime v) { value = v; }
    }

    // For testing strict mode with custom format
    static class StrictWrapper {
        @JsonFormat(pattern = "HH:mmXXX", lenient = OptBoolean.FALSE)
        public OffsetTime value;

        public StrictWrapper() { }
        public StrictWrapper(OffsetTime v) { value = v; }
    }

    private final ObjectMapper MAPPER = newMapper();
    private final ObjectReader READER = MAPPER.readerFor(OffsetTime.class);

    @Test
    public void testDeserializationAsTimestamp() throws Exception
    {
        final ZoneOffset Z_0630 = ZoneOffset.of("-0630");
        final ZoneOffset Z_1100 = ZoneOffset.of("+1100");
        ObjectReader r = READER.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        assertEquals(OffsetTime.of(15, 43, 0, 0, ZoneOffset.of("+0300")),
                r.readValue("[15,43,\"+0300\"]"));
        assertEquals(OffsetTime.of(9, 22, 0, 57000000, Z_0630),
                r.readValue("[9,22,0,57,\"-06:30\"]"));
        // values beyond millis taken as nanos
        assertEquals(OffsetTime.of(22, 31, 5, 829837, Z_1100),
                r.readValue("[22,31,5,829837,\"+11:00\"]"));
        assertEquals(OffsetTime.of(22, 31, 5, 829000000, Z_1100),
                r.readValue("[22,31,5,829,\"+11:00\"]"));

        assertEquals(OffsetTime.of(9, 22, 57, 0, Z_0630),
                READER.readValue("[9,22,57,\"-06:30\"]"));

        r = READER.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        assertEquals(OffsetTime.of(9, 22, 0, 57, Z_0630),
                r.readValue("[9,22,0,57,\"-06:30\"]"));
        assertEquals(OffsetTime.of(22, 31, 5, 829837, Z_1100),
                r.readValue("[22,31,5,829837,\"+11:00\"]"));

        // and via per-property `@JsonFormat` overrides (which win over reader setting)
        WrapperWithReadTimestampsAsNanosEnabled actual = newMapper()
                .readerFor(WrapperWithReadTimestampsAsNanosEnabled.class)
                .with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .readValue(a2q("{'value':[9,22,0,57,'-06:30']}"));
        assertEquals(OffsetTime.of(9, 22, 0, 57, Z_0630), actual.value);

        ObjectReader wr = newMapper().readerFor(WrapperWithReadTimestampsAsNanosDisabled.class)
                .with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        WrapperWithReadTimestampsAsNanosDisabled actual2 = wr.readValue(a2q("{'value':[9,22,0,57,'-06:30']}"));
        assertEquals(OffsetTime.of(9, 22, 0, 57000000, Z_0630), actual2.value);
        actual2 = wr.readValue(a2q("{'value':[9,22,0,4257,'-06:30']}"));
        assertEquals(OffsetTime.of(9, 22, 0, 4257, Z_0630), actual2.value);
    }

    @Test
    public void testDeserializationBadOrCorruptOffset() throws Exception
    {
        ObjectReader reader = newMapper().readerFor(WrapperWithReadTimestampsAsNanosDisabled.class)
                .with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        DatabindException de = assertThrows(DatabindException.class,
                () -> reader.readValue(a2q("{'value':[9,22,0,4257,'-25:30']}")));
        assertThat(de).hasMessageContaining("value -25 is not in the range -18 to 18");

        de = assertThrows(DatabindException.class,
                () -> reader.readValue(a2q("{'value':[9,22,0,4257,'corrupt-offset']}")));
        assertThat(de).hasMessageContaining("Invalid ID for ZoneOffset, invalid format: corrupt-offset");
    }

    @Test
    public void testDeserializationFromString01() throws Exception
    {
        OffsetTime time = OffsetTime.of(15, 43, 0, 0, ZoneOffset.of("+0300"));
        OffsetTime value = READER.readValue('"' + time.toString() + '"');
        assertEquals(time, value, "The value is not correct.");

        time = OffsetTime.of(9, 22, 57, 0, ZoneOffset.of("-0630"));
        value = READER.readValue('"' + time.toString() + '"');
        assertEquals(time, value, "The value is not correct.");

        time = OffsetTime.of(22, 31, 5, 829837, ZoneOffset.of("+1100"));
        value = READER.readValue('"' + time.toString() + '"');
        assertEquals(time, value, "The value is not correct.");

        assertEquals(OffsetTime.of(12, 0, 0, 0, ZoneOffset.UTC),
                READER.readValue(a2q("'12:00Z'")));
    }

    @Test
    public void testBadDeserializationFromString01() throws Throwable
    {
        try {
            READER.readValue(q("notanoffsettime"));
            fail("Should nae pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "Cannot deserialize value of type `java.time.OffsetTime` from String");
        }
    }

    @Test
    public void testDeserializationWithTypeInfo() throws Exception
    {
        final String prefix = "[\"" + OffsetTime.class.getName() + "\",";
        final ObjectReader r = newMapperBuilder()
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build()
                .readerFor(Temporal.class);
        OffsetTime time = OffsetTime.of(22, 31, 5, 829837, ZoneOffset.of("+1100"));
        _verifyTyped(time, r.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                prefix + "[22,31,5,829837,\"+11:00\"]]");
        _verifyTyped(OffsetTime.of(22, 31, 5, 422000000, ZoneOffset.of("+1100")),
                r.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS),
                prefix + "[22,31,5,422,\"+11:00\"]]");
        _verifyTyped(time, r, prefix + "\"" + time.toString() + "\"]");
    }

    private void _verifyTyped(OffsetTime exp, ObjectReader r, String json) throws Exception
    {
        Temporal value = r.readValue(json);
        assertInstanceOf(OffsetTime.class, value, json);
        assertEquals(exp, value, json);
    }

    // for [datatype-jsr310#45]
    @Test
    public void testDeserOfArrayOf() throws Exception
    {
        final String JSON = a2q
                ("{'name':'test','objects':[{'partDate':[2015,10,13],'starttime':[15,7,'+0'],'endtime':[2,14,'+0'],'comments':'in the comments'}]}");
        Pojo45s result = READER.forType(Pojo45s.class).readValue(JSON);
        assertNotNull(result);
        assertNotNull(result.objects);
        assertEquals(1, result.objects.size());
    }

    @Test
    public void testDeserializationAsArray() throws Throwable
    {
        // disabled by default; not the greatest error message...
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> READER.readValue(a2q("['12:00Z']")));
        verifyException(e, "Unexpected token (VALUE_STRING) within Array, expected");
        // empty array works even without the feature enabled
        assertNull(READER.readValue(a2q("[]")));

        // but may be enabled
        OffsetTime value = READER.with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .readValue(a2q("['12:00Z']"));
        assertEquals(OffsetTime.of(12, 0, 0, 0, ZoneOffset.UTC), value);
        assertNull(READER.with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS,
                    DeserializationFeature.ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT)
            .readValue("[]"));
    }

    /*
    /**********************************************************
    /* Tests for empty string handling
    /**********************************************************
     */

    @Test
    public void testDeserializeNullAndEmptyString() throws Exception
    {
        verifyLenientNullAndEmptyString(OffsetTime.class);
        verifyStrictNullAndEmptyString(OffsetTime.class);
    }

    /*
    /**********************************************************
    /* Tests for custom pattern/format (covers withDateFormat)
    /**********************************************************
     */

    @Test
    public void testDeserializationWithCustomPattern() throws Exception
    {
        ObjectReader reader = MAPPER.readerFor(WrapperWithCustomPattern.class);

        OffsetTime expected = OffsetTime.of(15, 30, 45, 0, ZoneOffset.ofHours(2));
        WrapperWithCustomPattern result = reader.readValue(a2q("{'value':'15:30:45+02:00'}"));
        assertEquals(expected, result.value);

        // Also test with UTC offset
        expected = OffsetTime.of(10, 15, 30, 0, ZoneOffset.UTC);
        result = reader.readValue(a2q("{'value':'10:15:30Z'}"));
        assertEquals(expected, result.value);

        // The strict wrapper expects HH:mmXXX format, so full timestamp should fail
        assertThrows(MismatchedInputException.class,
                () -> MAPPER.readValue("{\"value\":\"15:30:45+02:00\"}", StrictWrapper.class));
    }

    /*
    /**********************************************************
    /* Tests for TRUNCATE_TO_MSECS_ON_READ feature
    /**********************************************************
     */

    @Test
    public void testDeserializationTruncateToMillis() throws Exception
    {
        ObjectReader reader = MAPPER.readerFor(OffsetTime.class)
                .with(DateTimeFeature.TRUNCATE_TO_MSECS_ON_READ);

        // From string with nanoseconds
        OffsetTime result = reader.readValue("\"10:30:45.123456789+02:00\"");
        assertEquals(123000000, result.getNano(), "Nanoseconds should be truncated to milliseconds");
        assertEquals(10, result.getHour());
        assertEquals(30, result.getMinute());
        assertEquals(45, result.getSecond());

        // From array with nanoseconds
        result = reader.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .readValue("[10,30,45,123456789,\"+02:00\"]");
        assertEquals(123000000, result.getNano(), "Nanoseconds from array should be truncated to milliseconds");

        // Value already at millisecond precision should remain unchanged
        result = reader.readValue("\"10:30:45.123+02:00\"");
        assertEquals(123000000, result.getNano());
    }

    /*
    /**********************************************************
    /* Tests for error cases
    /**********************************************************
     */

    @Test
    public void testDeserializationFromIntegerFails() throws Exception
    {
        // OffsetTime cannot be deserialized from a standalone integer
        // (needs timezone info)
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> READER.readValue("12345"));
        verifyException(e, "raw timestamp");
    }

    @Test
    public void testDeserializationFromArrayMissingMinutes()
    {
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> READER.readValue("[10]"));
        verifyException(e, "minutes");
    }

    @Test
    public void testDeserializationFromArrayMissingTimeZone() throws Exception
    {
        // Array with numeric values (or just hour and minute) but missing timezone string at the end
        for (String json : new String[] { "[10,30,45,123]", "[10,30]" }) {
            MismatchedInputException e = assertThrows(MismatchedInputException.class,
                    () -> READER.readValue(json), json);
            verifyException(e, "Expected string for TimeZone");
        }
    }
}
