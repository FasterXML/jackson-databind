package tools.jackson.databind.ext.javatime.deser;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonFormat.Feature;


import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

public class ZonedDateTimeDeserTest extends DateTimeTestBase
{
    private final ObjectReader READER = newMapper().readerFor(ZonedDateTime.class);

    private final ObjectReader READER_NON_NORMALIZED_ZONEID = JsonMapper.builder()
            .disable(DateTimeFeature.NORMALIZE_DESERIALIZED_ZONE_ID)
            .build()
            .readerFor(ZonedDateTime.class);
    

    static class WrapperWithFeatures {
        @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
        public ZonedDateTime value;
    }

    static class WrapperWithReadTimestampsAsNanosDisabled {
        @JsonFormat(
            without=Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public ZonedDateTime value;

        public WrapperWithReadTimestampsAsNanosDisabled() { }
        public WrapperWithReadTimestampsAsNanosDisabled(ZonedDateTime v) { value = v; }
    }

    static class WrapperWithReadTimestampsAsNanosEnabled {
        @JsonFormat(
            with=Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public ZonedDateTime value;

        public WrapperWithReadTimestampsAsNanosEnabled() { }
        public WrapperWithReadTimestampsAsNanosEnabled(ZonedDateTime v) { value = v; }
    }

    @Test
    public void testDeserFromString() throws Exception
    {
        assertEquals(ZonedDateTime.of(2000, 1, 1, 12, 0, 0, 0, ZoneOffset.UTC),
                READER.readValue(q("2000-01-01T12:00Z")),
                "The value is not correct.");
    }

    // [modules-java#281]
    @Test
    public void testDeserFromStringNoZoneIdNormalization() throws Exception
    {
        // 11-Nov-2023, tatu: Not sure this is great test but... does show diff
        //   behavior with and without `JavaTimeFeature.NORMALIZE_DESERIALIZED_ZONE_ID`
        assertEquals(ZonedDateTime.of(2000, 1, 1, 12, 0, 0, 0, TimeZone.getTimeZone("UTC").toZoneId()),
                READER_NON_NORMALIZED_ZONEID.readValue(q("2000-01-01T12:00Z")),
                "The value is not correct.");
    }

    @Test
    public void testDeserializationAsInt() throws Exception
    {
        WrapperWithReadTimestampsAsNanosDisabled actual = newMapper()
                .readerFor(WrapperWithReadTimestampsAsNanosDisabled.class)
                .readValue(a2q("{'value':1001}"));
        assertEquals(ZonedDateTime.of(LocalDateTime.ofEpochSecond(1, 1000000, ZoneOffset.UTC), ZoneOffset.UTC),
                actual.value);

        WrapperWithReadTimestampsAsNanosEnabled actual2 = newMapper()
                .readerFor(WrapperWithReadTimestampsAsNanosEnabled.class)
                .readValue(a2q("{'value':1}"));
        assertEquals(ZonedDateTime.of(LocalDateTime.ofEpochSecond(1, 0, ZoneOffset.UTC), ZoneOffset.UTC),
                actual2.value);
    }

    @Test
    public void testDeserializationComparedToStandard() throws Throwable
    {
        String inputString = "2021-02-01T19:49:04.0513486Z";
        assertEquals(DateTimeFormatter.ISO_ZONED_DATE_TIME.parse(inputString, ZonedDateTime::from),
                READER.readValue(q(inputString)),
                "The value is not correct.");

        inputString = "2021-02-01T19:49:04.0513486Z[UTC]";
        ZonedDateTime converted = newMapperBuilder()
                .configure(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE, false)
                .build()
                .readerFor(ZonedDateTime.class).readValue(q(inputString));
        assertEquals(DateTimeFormatter.ISO_ZONED_DATE_TIME.parse(inputString, ZonedDateTime::from),
                converted,
                "The value is not correct.");
    }

    @Test
    public void testBadDeserializationAsString01() throws Throwable
    {
        try {
            READER.readValue(q("notazone"));
            fail("Should nae pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "Cannot deserialize value of type `java.time.ZonedDateTime` from String");
        }
    }
    
    @Test
    public void testDeserializationAsArray() throws Throwable
    {
        // disabled by default
        for (String json : new String[] { "[\"2000-01-01T12:00Z\"]", "[]" }) {
            MismatchedInputException e = assertThrows(MismatchedInputException.class,
                    () -> READER.readValue(json), json);
            verifyException(e, "Cannot deserialize value of type `java.time.ZonedDateTime` from Array");
        }
        final ObjectReader unwrapping = newMapper()
                .readerFor(ZonedDateTime.class)
                .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS);
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> unwrapping.readValue("[]"));
        verifyException(e, "Cannot deserialize value of type `java.time.ZonedDateTime` from Array");

        // but may be enabled
        assertEquals(ZonedDateTime.of(2000, 1, 1, 12, 0, 0, 0, ZoneOffset.UTC),
                unwrapping.readValue("[\"2000-01-01T12:00Z\"]"));
        assertNull(unwrapping.with(DeserializationFeature.ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT)
                .readValue("[]"));
    }

    @Test
    public void testDeserializationWithZonePreserved() throws Throwable
    {
        WrapperWithFeatures wrapper = newMapper()
                .readerFor(WrapperWithFeatures.class)
                .readValue("{\"value\":\"2000-01-01T12:00+01:00\"}");
        assertEquals(ZonedDateTime.of(2000, 1, 1, 12, 0, 0 ,0, ZoneOffset.ofHours(1)),
                wrapper.value,
                "Timezone should be preserved.");
    }

    /*
    /**********************************************************
    /* Tests for empty string handling
    /**********************************************************
     */

    @Test
    public void testDeserializeNullAndEmptyString() throws Exception
    {
        verifyLenientNullAndEmptyString(ZonedDateTime.class);
        verifyStrictNullAndEmptyString(ZonedDateTime.class);
    }

    /*
    /**********************************************************
    /* Tests for ISO-8601 ZonedDateTimes that are colonless
    /**********************************************************
     */

    @Test
    public void testDeserializationWithoutColonInOffset() throws Throwable
    {
        ObjectReader r = READER.forType(WrapperWithFeatures.class);
        WrapperWithFeatures wrapper = r.readValue("{\"value\":\"2000-01-01T12:00+0100\"}");
        assertEquals(ZonedDateTime.of(2000, 1, 1, 12, 0, 0 ,0, ZoneOffset.ofHours(1)),
                wrapper.value,
                "Value parses as if it were with colon");

        // and with TZDB
        wrapper = r.readValue("{\"value\":\"2000-01-01T12:00+0100[Europe/Paris]\"}");
        assertEquals(ZonedDateTime.of(2000, 1, 1, 12, 0, 0 ,0, ZoneId.of("Europe/Paris")),
                wrapper.value,
                "Timezone should be preserved.");
    }

    @Test
    public void ZonedDateTime_with_offset_can_be_deserialized() throws Exception {
        ObjectReader r = newMapper().readerFor(ZonedDateTime.class)
                .without(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE);

        String base = "2015-07-24T12:23:34.184";
        for (String offset : Arrays.asList("+00", "-00")) {
            String time = base + offset;
            if (!System.getProperty("java.version").startsWith("1.8")) {
                // JDK 8 cannot parse hour offsets without minutes
                assertEquals(ZonedDateTime.parse("2015-07-24T12:23:34.184Z"), r.readValue('"' + time + '"'));
            }
            assertEquals(ZonedDateTime.parse("2015-07-24T12:23:34.184Z"), r.readValue('"' + time + "00" + '"'));
            assertEquals(ZonedDateTime.parse("2015-07-24T12:23:34.184Z"), r.readValue('"' + time + ":00" + '"'));
            assertEquals(ZonedDateTime.parse("2015-07-24T12:23:34.184" + offset + ":30" ), r.readValue('"' + time + "30" + '"'));
            assertEquals(ZonedDateTime.parse("2015-07-24T12:23:34.184" + offset + ":30" ), r.readValue('"' + time + ":30" + '"'));
        }

        for (String prefix : Arrays.asList("-", "+")) {
            for (String hours : Arrays.asList("00", "01", "02", "03", "11", "12")) {
                String time = base + prefix + hours;
                ZonedDateTime expectedHour = ZonedDateTime.parse(time + ":00");
                if (!System.getProperty("java.version").startsWith("1.8")) {
                    // JDK 8 cannot parse hour offsets without minutes
                    assertEquals(expectedHour, r.readValue('"' + time + '"'));
                }
                assertEquals(expectedHour, r.readValue('"' + time + "00" + '"'));
                assertEquals(expectedHour, r.readValue('"' + time + ":00" + '"'));
                assertEquals(ZonedDateTime.parse(time + ":30"), r.readValue('"' + time + "30" + '"'));
                assertEquals(ZonedDateTime.parse(time + ":30"), r.readValue('"' + time + ":30" + '"'));
            }
        }
    }
}
