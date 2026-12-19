package tools.jackson.databind.ext.javatime.deser;

import java.time.*;
import java.time.temporal.Temporal;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.annotation.OptBoolean;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonFormat.Feature;

import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.exc.InvalidFormatException;

import tools.jackson.databind.*;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.ext.javatime.DateTimeParseException;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

public class LocalDateDeserTest extends DateTimeTestBase
{
    private final ObjectMapper MAPPER = newMapper();
    private final ObjectReader READER = MAPPER.readerFor(LocalDate.class);
    private final ObjectReader READER_USING_TIME_ZONE = JsonMapper.builder()
        .enable(DateTimeFeature.USE_TIME_ZONE_FOR_LENIENT_DATE_PARSING)
        .build()
        .readerFor(LocalDate.class);


    final static class Wrapper {
        @JsonFormat(pattern="yyyy_MM_dd'T'HH:mmZ",
                shape=JsonFormat.Shape.STRING)
        public LocalDate value;

        public Wrapper() { }
        public Wrapper(LocalDate v) { value = v; }
    }

    final static class ShapeWrapper {
        @JsonFormat(shape=JsonFormat.Shape.NUMBER_INT)
        public LocalDate date;

        public ShapeWrapper() { }
        public ShapeWrapper(LocalDate v) { date = v; }
    }

    static class StrictWrapperWithFormat {
        @JsonFormat(pattern="yyyy-MM-dd",
                lenient = OptBoolean.FALSE)
        public LocalDate value;

        public StrictWrapperWithFormat() { }
        public StrictWrapperWithFormat(LocalDate v) { value = v; }
    }

    final static class StrictWrapperWithYearOfEra {
        @JsonFormat(pattern="yyyy-MM-dd G",
                lenient = OptBoolean.FALSE)
        public LocalDate value;

        public StrictWrapperWithYearOfEra() { }
        public StrictWrapperWithYearOfEra(LocalDate v) { value = v; }
    }

    final static class StrictWrapperWithYearWithoutEra {
        @JsonFormat(pattern="uuuu-MM-dd",
                lenient = OptBoolean.FALSE)
        public LocalDate value;

        public StrictWrapperWithYearWithoutEra() { }
        public StrictWrapperWithYearWithoutEra(LocalDate v) { value = v; }
    }

    /*
    /**********************************************************
    /* Deserialization from Int array representation
    /**********************************************************
     */
    
    @Test
    public void testDeserializationAsTimestamp()
    {
        assertEquals(LocalDate.of(1986, Month.JANUARY, 17), READER.readValue("[1986,1,17]"));
        assertEquals(LocalDate.of(2013, Month.AUGUST, 21), READER.readValue("[2013,8,21]"));
    }

    /*
    /**********************************************************
    /* Deserialization from String representation
    /**********************************************************
     */
    
    @Test
    public void testDeserializationAsString01()
    {
        assertEquals(LocalDate.of(2000, Month.JANUARY, 1), READER.readValue(q("2000-01-01")));

        LocalDate date = LocalDate.of(1986, Month.JANUARY, 17);
        assertEquals(date, READER.readValue('"' + date.toString() + '"'));

        date = LocalDate.of(2013, Month.AUGUST, 21);
        assertEquals(date, READER.readValue('"' + date.toString() + '"'));
    }

    @Test
    public void testDeserializationAsString02()
    {
        LocalDateTime date = LocalDateTime.now();
        assertEquals(date.toLocalDate(), READER.readValue('"' + date.toString() + '"'));
    }

    @Test
    public void testLenientDeserializationAsString() throws Exception
    {
        for (ObjectReader r : new ObjectReader[] { READER,
                READER.with(TimeZone.getTimeZone(Z_BUDAPEST)), READER_USING_TIME_ZONE }) {
            Instant instant = Instant.now();
            LocalDate value = r.readValue(q(instant.toString()));
            assertEquals(LocalDateTime.ofInstant(instant, ZoneOffset.UTC).toLocalDate(), value);
        }
    }

    @ParameterizedTest
    @CsvSource({
        "Europe/Budapest, 2024-07-21T21:59:59Z, 2024-07-21",
        "Europe/Budapest, 2024-07-21T22:00:00Z, 2024-07-22",
        "America/Chicago, 2024-07-22T04:59:59Z, 2024-07-21",
        "America/Chicago, 2024-07-22T05:00:00Z, 2024-07-22"
    })
    public void testLenientDeserializationAsString04(TimeZone zone, String string, LocalDate expected) throws Exception
    {
        ObjectReader reader = READER_USING_TIME_ZONE.with(zone);
        LocalDate value = reader.readValue(q(string));
        assertEquals(expected, value);
    }

    @Test
    public void testBadDeserializationAsString()
    {
        for (String input : new String[] { "notalocaldate", "2015-06-19TShouldNotParse" }) {
            MismatchedInputException e = assertThrows(MismatchedInputException.class,
                    () -> READER.readValue(q(input)), input);
            verifyException(e, "Cannot deserialize value of type");
            verifyException(e, "from String \"");
        }
    }

    @Test
    public void testDeserializationWithTypeInfo01()
    {
        ObjectMapper mapper = mapperBuilder()
               .addMixIn(Temporal.class, MockObjectConfiguration.class)
               .build();
        LocalDate date = LocalDate.of(2005, Month.NOVEMBER, 5);
        Temporal value = mapper.readValue(
                "[\"" + LocalDate.class.getName() + "\",\"" + date.toString() + "\"]", Temporal.class
                );
        assertEquals(date, value);
    }

    /*
    /**********************************************************
    /* Deserialization from alternate representation: int (number
    /* of days since Epoch)
    /**********************************************************
     */

    // By default, lenient handling on so we can do this:
    @Test
    public void testLenientDeserializeFromInt()
    {
        assertEquals(LocalDate.of(1970, Month.JANUARY, 3), READER.readValue("2"));

        assertEquals(LocalDate.of(1970, Month.FEBRUARY, 10), READER.readValue("40"));
    }

    @Test
    public void testInvalidEpochDayValueInLenientMode()
    {
        // Test with an invalid epoch day value that causes DateTimeException
        // even in lenient mode (default)
        try {
            READER.readValue("-922337203685");
            fail("Should not pass");
        } catch (DateTimeParseException e) {
            // Verify it's a DateTimeParseException, not DateTimeException
            verifyException(e, "Failed to deserialize");
            verifyException(e, "java.time.LocalDate");
            verifyException(e, "-922337203685");
            verifyException(e, "Invalid value for EpochDay");
        }
    }

    // But with alternate setting, not so
    @Test
    public void testStricDeserializeFromInt()
    {
        ObjectMapper mapper = mapperBuilder()
                .withConfigOverride(LocalDate.class,
                        c -> c.setFormat(JsonFormat.Value.forLeniency(false))
                )
                .build();
        try {
            mapper.readValue("2", LocalDate.class);
            fail("Should not pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "Cannot deserialize instance of");
            verifyException(e, "not allowed because 'strict' mode set for property or type");
        }

        // 17-Aug-2019, tatu: Should possibly test other mechanism too, but for now let's
        //    be content with just one...
    }

    /*
    /**********************************************************
    /* Tests for empty string handling
    /**********************************************************
     */

    @Test
    public void testDeserializeNullAndEmptyString() throws Exception
    {
        verifyLenientNullAndEmptyString(LocalDate.class);
        verifyStrictNullAndEmptyString(LocalDate.class);
    }

    /*
    /**********************************************************
    /* Tests for alternate array handling
    /**********************************************************
     */
    
    @Test
    public void testDeserializationAsArray()
    {
        // disabled by default
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> READER.readValue("[\"2000-01-01\"]"));
        verifyException(e, "Unexpected token (VALUE_STRING) within Array");
        // empty array works even without the feature enabled
        assertNull(READER.readValue("[]"));

        // but may be enabled
        LocalDate actual = READER
                .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .readValue("[\"2000-01-01\"]");
        assertEquals(LocalDate.of(2000, 1, 1), actual);
        assertNull(READER
                .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS,
                        DeserializationFeature.ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT)
                .readValue("[]"));
    }

    /*
    /**********************************************************
    /* Custom format
    /**********************************************************
     */

    // for [datatype-jsr310#37]
    @Test
    public void testCustomFormat()
    {
        Wrapper w = MAPPER.readValue("{\"value\":\"2015_07_28T13:53+0300\"}", Wrapper.class);
        LocalDate date = w.value; 
        assertEquals(28, date.getDayOfMonth());
    }

    /*
    /**********************************************************
    /* Strict Custom format
    /**********************************************************
     */

    // for [modules-java8#148]
    @Test
    public void testStrictWithCustomFormat()
    {
        // 25-Mar-2021, tatu: Really bad exception message we got for invalid format...
        //   but it is what it is
        for (String value : new String[] { "2019-11-31", "2019-11-30" }) {
            InvalidFormatException e = assertThrows(InvalidFormatException.class,
                    () -> MAPPER.readValue(a2q("{'value':'"+value+"'}"), StrictWrapperWithFormat.class),
                    value);
            verifyException(e, "Cannot deserialize value of type `java.time.LocalDate` from String");
            verifyException(e, "\""+value+"\"");
        }

        // with year-of-era
        for (String value : new String[] { "2019-11-30", "2019-11-31 AD" }) {
            assertThrows(InvalidFormatException.class,
                    () -> MAPPER.readValue(a2q("{'value':'"+value+"'}"), StrictWrapperWithYearOfEra.class),
                    value);
        }
        StrictWrapperWithYearOfEra w = MAPPER.readValue("{\"value\":\"2019-11-30 AD\"}", StrictWrapperWithYearOfEra.class);
        assertEquals(LocalDate.of(2019, 11, 30), w.value);

        // with year, without era
        for (String value : new String[] { "2019-11-30 AD", "2019-11-31" }) {
            assertThrows(InvalidFormatException.class,
                    () -> MAPPER.readValue(a2q("{'value':'"+value+"'}"), StrictWrapperWithYearWithoutEra.class),
                    value);
        }
        StrictWrapperWithYearWithoutEra w2 = MAPPER.readValue("{\"value\":\"2019-11-30\"}", StrictWrapperWithYearWithoutEra.class);
        assertEquals(LocalDate.of(2019, 11, 30), w2.value);
    }

    /*
    /**********************************************************************
    /* Case-insensitive tests
    /**********************************************************************
     */

    @Test
    public void testDeserializationCaseInsensitiveEnabledOnValue()
    {
        ObjectMapper mapper = newMapperBuilder()
                .withConfigOverride(LocalDate.class, o -> o.setFormat(JsonFormat.Value
                        .forPattern("dd-MMM-yyyy")
                        .withFeature(Feature.ACCEPT_CASE_INSENSITIVE_VALUES))
                )
                .build();
        ObjectReader reader = mapper.readerFor(LocalDate.class);
        String[] jsons = new String[] { q("01-Jan-2000"), q("01-JAN-2000"),
                q("01-jan-2000")};
        for (String json : jsons) {
            expectSuccess(reader, LocalDate.of(2000, Month.JANUARY, 1), json);
        }
    }
    
    @Test
    public void testDeserializationCaseInsensitiveEnabled()
    {
        final ObjectMapper mapper = mapperBuilder()
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_VALUES)
                .withConfigOverride(LocalDate.class, o -> o.setFormat(
                        JsonFormat.Value.forPattern("dd-MMM-yyyy")))
                .build();
        ObjectReader reader = mapper.readerFor(LocalDate.class);
        String[] jsons = new String[] { q("01-Jan-2000"), q("01-JAN-2000"),
                q("01-jan-2000")};
        for(String json : jsons) {
            expectSuccess(reader, LocalDate.of(2000, Month.JANUARY, 1), json);
        }
    }
    
    @Test
    public void testDeserializationCaseInsensitiveDisabled()
    {
        ObjectReader reader = mapperBuilder()
                .configure(MapperFeature.ACCEPT_CASE_INSENSITIVE_VALUES, false)
                .withConfigOverride(LocalDate.class, o -> o.setFormat(
                        JsonFormat.Value.forPattern("dd-MMM-yyyy")))
                .build()
                .readerFor(LocalDate.class);
        expectSuccess(reader, LocalDate.of(2000, Month.JANUARY, 1), q("01-Jan-2000"));

        // and with invalid date
        final ObjectReader reader2 = mapperBuilder()
                .configure(MapperFeature.ACCEPT_CASE_INSENSITIVE_VALUES, false)
                .withConfigOverride(LocalDate.class, o -> JsonFormat.Value.forPattern("dd-MMM-yyyy"))
                .build()
                .readerFor(LocalDate.class);
        for (String json : new String[] { q("01-JAN-2000"), q("01-jan-2000")}) {
            MismatchedInputException e = assertThrows(MismatchedInputException.class,
                    () -> reader2.readValue(a2q(json)), json);
            verifyException(e, "Cannot deserialize value of type `java.time.LocalDate` from String ");
        }
    }

    /*
    /**********************************************************************
    /* Tests for issue 58 - NUMBER_INT should be specified when deserializing
    /* LocalDate as EpochDays
    /**********************************************************************
     */

    @Test
    public void testLenientDeserializeFromNumberInt() {
        ObjectMapper mapper = newMapperBuilder()
                .withConfigOverride(LocalDate.class,
                        o -> o.setFormat(JsonFormat.Value.forShape(JsonFormat.Shape.NUMBER_INT)))
                .build();

        assertEquals(LocalDate.of(1970, Month.MAY, 4),
            mapper.readValue("123", LocalDate.class));
    }

    @Test
    public void testStrictDeserializeFromNumberIntOrString()
    {
        ObjectMapper mapper = newMapperBuilder()
                .withConfigOverride(LocalDate.class,
                        o -> o.setFormat(JsonFormat.Value.forLeniency(false)))
                .build();

        ShapeWrapper w = mapper.readValue("{\"date\":123}", ShapeWrapper.class);
        assertEquals(LocalDate.of(1970, Month.MAY, 4), w.date);

        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> mapper.readValue("{\"value\":123}", Wrapper.class));
        verifyException(e, "Cannot deserialize instance of `java.time.LocalDate`");
    }

    @Test
    public void testInvalidEpochDayValue()
    {
        // Test with an invalid epoch day value that causes DateTimeException
        ObjectMapper mapper = newMapperBuilder()
                .withConfigOverride(LocalDate.class,
                        o -> o.setFormat(JsonFormat.Value.forShape(JsonFormat.Shape.NUMBER_INT)))
                .build();
        
        try {
            mapper.readValue("-922337203685", LocalDate.class);
            fail("Should not pass");
        } catch (DateTimeParseException e) {
            // Verify it's a DateTimeParseException, not DateTimeException
            verifyException(e, "Failed to deserialize");
            verifyException(e, "java.time.LocalDate");
            verifyException(e, "-922337203685");
            verifyException(e, "Invalid value for EpochDay");
        }
    }

    /**********************************************************************
     *
     * coercion config test
     *
     /**********************************************************************
     */

    @Test
    public void testDeserializeWithCoercionActionFail() {
        ObjectMapper mapper = newMapperBuilder()
                .withCoercionConfig(LocalDate.class, cfg ->
                    cfg.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                ).build();
        MismatchedInputException exception = assertThrows(MismatchedInputException.class,
                () -> mapper.readValue("123", LocalDate.class));
        verifyException(exception, "Cannot coerce Integer value (123) to `java.time.LocalDate`");

        ObjectMapper mapper2 = newMapperBuilder()
                .withCoercionConfig(LocalDate.class, cfg ->
                    cfg.setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail)
                ).build();
        exception = assertThrows(MismatchedInputException.class,
                () -> mapper2.readValue(a2q("{'value':''}"), Wrapper.class));
        verifyException(exception, "Cannot coerce empty String (\"\") to `java.time.LocalDate`");
    }

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */

   private void expectSuccess(ObjectReader reader, Object exp, String json) {
        final LocalDate value = reader.readValue(a2q(json));
        assertNotNull(value);
        assertEquals(exp, value);
    }
}
