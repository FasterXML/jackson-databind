package tools.jackson.databind.ext.javatime.deser;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.exc.StreamConstraintsException;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.DateTimeParseException;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;
import tools.jackson.databind.ext.javatime.util.DecimalUtils;

import static org.junit.jupiter.api.Assertions.*;
import static tools.jackson.databind.ext.javatime.deser.InstantDeserializer.ISO8601_COLONLESS_OFFSET_REGEX;

public class InstantDeserTest extends DateTimeTestBase
{
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ISO_INSTANT;
    private static final String CUSTOM_PATTERN = "yyyy-MM-dd HH:mm:ss";

    static class Wrapper {
        @JsonFormat(
                // 22-Jun-2015, tatu: I'll be damned if I understand why pattern does not
                //    work here... but it doesn't. Someone with better date-fu has to come
                //   and fix this; until then I will only verify that we can force textual
                //    representation here
                //pattern="YYYY-mm-dd",
                shape=JsonFormat.Shape.STRING
        )
        public Instant value;

        public Wrapper() { }
        public Wrapper(Instant v) { value = v; }
    }

    static class WrapperWithCustomPattern {
        @JsonFormat(
                pattern = CUSTOM_PATTERN,
                shape=JsonFormat.Shape.STRING,
                timezone = "UTC"
        )
        public Instant valueInUTC;

        public WrapperWithCustomPattern() { }
        public WrapperWithCustomPattern(Instant v) {
            valueInUTC = v;
        }
    }

    static class WrapperWithReadTimestampsAsNanosDisabled {
        @JsonFormat(
            without=JsonFormat.Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public Instant value;

        public WrapperWithReadTimestampsAsNanosDisabled() { }
        public WrapperWithReadTimestampsAsNanosDisabled(Instant v) { value = v; }
    }

    static class WrapperWithReadTimestampsAsNanosEnabled {
        @JsonFormat(
            with=JsonFormat.Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public Instant value;

        public WrapperWithReadTimestampsAsNanosEnabled() { }
        public WrapperWithReadTimestampsAsNanosEnabled(Instant v) { value = v; }
    }

    private final ObjectMapper MAPPER = newMapper();
    private final ObjectReader READER = MAPPER.readerFor(Instant.class);

    /*
    /**********************************************************************
    /* Basic deserialization from floating point value (seconds with fractions)
    /**********************************************************************
     */
    
    @Test
    public void testDeserializationAsFloat() throws Exception {
        assertEquals(Instant.ofEpochSecond(0L), READER.readValue("0.000000000"));
        assertEquals(Instant.ofEpochSecond(123456789L, 183917322),
                READER.readValue("123456789.183917322"));
        Instant date = Instant.now();
        assertEquals(date, READER.readValue(
                DecimalUtils.toDecimal(date.getEpochSecond(), date.getNano())));
    }

    @Test
    public void testDeserializationAsFloatEdgeCases() throws Exception
    {
        // upper-bound of Instant
        Instant value = READER.readValue(Instant.MAX.getEpochSecond() + ".999999999");
        assertEquals(Instant.MAX, value);
        assertEquals(999999999, value.getNano());

        // lower-bound of Instant
        value = READER.readValue(Instant.MIN.getEpochSecond() + ".0");
        assertEquals(Instant.MIN, value);
        assertEquals(0, value.getNano());

        // Instant can't go this low; nor 1ns beyond the upper/lower bound
        for (String input : new String[] {
                Instant.MIN.getEpochSecond() + ".1",
                (Instant.MAX.getEpochSecond() + 1) + ".0",
                (Instant.MIN.getEpochSecond() - 1) + ".0" }) {
            assertThrows(DateTimeParseException.class, () -> READER.readValue(input), input);
        }
    }

    // Values outside of `long` range used to silently wrap around (keeping only
    // the lower 64 bits), or result in zero at or above 1e64
    @Test
    public void deserializationAsFloatOutOfLongRange() throws Exception
    {
        _verifyOutOfRange("18446744073709551617.5");
        _verifyOutOfRange("-18446744073709551615.0");
        _verifyOutOfRange("1e19");
        _verifyOutOfRange("-1e19");
        _verifyOutOfRange("1e64");
        _verifyOutOfRange("-1e64");
    }

    /**
     * Numbers with very large negative exponents can take a long time,
     * but still result in zero.
     * https://github.com/FasterXML/jackson-databind/issues/2141
     */
    @Timeout(value = 800, unit = TimeUnit.MILLISECONDS)
    @Test
    public void deserializationAsFloatLargeNegativeExponents() throws Exception
    {
        for (String input : new String[] { "1e-10000000", "-1e-10000000" }) {
            assertEquals(0, READER.<Instant>readValue(input).getEpochSecond(), input);
        }
    }

    // Very large positive exponents must also be handled quickly; used to result in zero
    @Timeout(value = 800, unit = TimeUnit.MILLISECONDS)
    @Test
    public void deserializationAsFloatLargePositiveExponents() throws Exception
    {
        _verifyOutOfRange("1e10000000");
        _verifyOutOfRange("-1e10000000");
        // `precision() - scale()` would overflow `int` here
        _verifyOutOfRange("1e2147483638");
    }

    // Zero is zero, whatever its exponent
    @Test
    public void deserializationAsFloatZeroWithExponent() throws Exception
    {
        assertEquals(Instant.EPOCH, READER.readValue("0e20"));
        assertEquals(Instant.EPOCH, READER.readValue("-0e100"));
    }

    private void _verifyOutOfRange(String input)
    {
        DateTimeParseException e = assertThrows(DateTimeParseException.class,
                () -> READER.readValue(input), input);
        assertInstanceOf(ArithmeticException.class, e.getCause(), input);
    }

    /*
    /**********************************************************************
    /* Basic deserialization from Integer (long) value, as nanos
    /**********************************************************************
     */
    
    @Test
    public void testDeserializationAsIntNanoseconds() throws Exception
    {
        final ObjectReader r = READER.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        assertEquals(Instant.ofEpochSecond(0L), r.readValue("0"));
        assertEquals(Instant.ofEpochSecond(123456789L), r.readValue("123456789"));

        Instant date = Instant.now();
        date = date.minus(date.getNano(), ChronoUnit.NANOS);
        assertEquals(date, r.readValue(Long.toString(date.getEpochSecond())));

        WrapperWithReadTimestampsAsNanosEnabled actual = MAPPER
                .readerFor(WrapperWithReadTimestampsAsNanosEnabled.class)
                .readValue(a2q("{'value':" + date.getEpochSecond() + "}"));
        assertEquals(date, actual.value);
    }

    @Test
    public void testDeserializationAsIntMilliseconds() throws Exception
    {
        final ObjectReader r = READER.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        assertEquals(Instant.ofEpochSecond(0L), r.readValue("0"));
        assertEquals(Instant.ofEpochSecond(123456789L, 422000000), r.readValue("123456789422"));

        Instant date = Instant.now();
        date = date.minus(date.getNano(), ChronoUnit.NANOS);
        assertEquals(date, r.readValue(Long.toString(date.toEpochMilli())));

        WrapperWithReadTimestampsAsNanosDisabled actual = MAPPER
                .readerFor(WrapperWithReadTimestampsAsNanosDisabled.class)
                .readValue(a2q("{'value':" + date.toEpochMilli() + "}"));
        assertEquals(date, actual.value);
    }

    @Test
    public void testInvalidEpochSecondValue() throws Exception
    {
        // Test with an invalid epoch second value that causes DateTimeException
        // Use a value beyond Instant.MAX
        long invalidValue = Long.MAX_VALUE;
        
        try {
            READER.readValue(String.valueOf(invalidValue));
            fail("Should not pass");
        } catch (DateTimeParseException e) {
            // Verify it's a DateTimeParseException, not DateTimeException
            verifyException(e, "Failed to deserialize");
            verifyException(e, "java.time.Instant");
            verifyException(e, String.valueOf(invalidValue));
            verifyException(e, "Instant exceeds minimum or maximum instant");
        }
    }

    /*
    /**********************************************************************
    /* Basic deserialization from String (ISO-8601 timestamps)
    /**********************************************************************
     */
    
    @Test
    public void testDeserializationAsString() throws Exception
    {
        for (Instant date : new Instant[] { Instant.ofEpochSecond(0L),
                Instant.ofEpochSecond(123456789L, 183917322), Instant.now() }) {
            assertEquals(date, READER.readValue('"' + FORMATTER.format(date) + '"'));
        }
    }

    /*
    /**********************************************************************
    /* Polymorphic deserialization, numeric timestamps
    /**********************************************************************
     */
    
    @Test
    public void testDeserializationWithTypeInfo() throws Exception
    {
        final String prefix = "[\"" + Instant.class.getName() + "\",";
        final ObjectReader r = newMapperBuilder()
                .addMixIn(Temporal.class, MockObjectConfiguration.class)
                .build()
                .readerFor(Temporal.class);
        _verifyTyped(Instant.ofEpochSecond(123456789L, 183917322),
                r, prefix + "123456789.183917322]");
        _verifyTyped(Instant.ofEpochSecond(123456789L, 0),
                r.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS), prefix + "123456789]");
        _verifyTyped(Instant.ofEpochSecond(123456789L, 422000000),
                r.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS), prefix + "123456789422]");
        Instant date = Instant.now();
        _verifyTyped(date, r, prefix + "\"" + FORMATTER.format(date) + "\"]");
    }

    private void _verifyTyped(Instant exp, ObjectReader r, String json) throws Exception
    {
        Temporal value = r.readValue(json);
        assertInstanceOf(Instant.class, value, json);
        assertEquals(exp, value, json);
    }

    /*
    /**********************************************************************
    /* Deserialization with custom pattern overrides (for String values)
    /**********************************************************************
     */
    
    @Test
    public void testCustomPatternWithAnnotations01() throws Exception
    {
        final Wrapper input = new Wrapper(Instant.ofEpochMilli(0));
        String json = MAPPER.writeValueAsString(input);
        assertEquals(a2q("{'value':'1970-01-01T00:00:00Z'}"), json);

        Wrapper result = MAPPER.readValue(json, Wrapper.class);
        assertEquals(input.value, result.value);
    }

    // [datatype-jsr310#69]
    @Test
    public void testCustomPatternWithAnnotations02() throws Exception
    {
        //Test date is pushed one year after start of the epoch just to avoid possible issues with UTC-X TZs which could
        //push the instant before tha start of the epoch
        final Instant instant = ZonedDateTime.ofInstant(Instant.ofEpochMilli(0), ZoneOffset.UTC).plusYears(1).toInstant();
        final DateTimeFormatter formatter = DateTimeFormatter.ofPattern(CUSTOM_PATTERN);
        final String valueInUTC = formatter.withZone(ZoneOffset.UTC).format(instant);

        final WrapperWithCustomPattern input = new WrapperWithCustomPattern(instant);
        String json = MAPPER.writeValueAsString(input);

        assertTrue(json.contains(a2q("'valueInUTC':'" + valueInUTC + "'")),
            "Instant in UTC timezone was not serialized as expected.");

        WrapperWithCustomPattern result = MAPPER.readValue(json, WrapperWithCustomPattern.class);
        assertEquals(input.valueInUTC, result.valueInUTC,
            "Instant in UTC timezone was not deserialized as expected.");
    }

    /*
    /**********************************************************************
    /* Deserialization, timezone overrides
    /**********************************************************************
     */

    // [jackson-modules-java8#18]
    @Test
    public void testDeserializationFromStringWithZeroZoneOffset() throws Exception {
        Instant date = Instant.now();
        for (String offset : new String[] { "+00:00", "+0000", "+00", "-00:00" }) {
            assertEquals(date, READER.readValue(formatWithZeroZoneOffset(date, offset)), offset);
        }
        for (String offset : new String[] { "+00:30", "+01:30" }) {
            assertNotEquals(date, READER.readValue(formatWithZeroZoneOffset(date, offset)), offset);
        }
    }

    private String formatWithZeroZoneOffset(Instant date, String offset){
        return '"' + FORMATTER.format(date).replaceFirst("Z$", offset) + '"';
    }

    /*
    /**********************************************************************
    /* Deserialization, misc other
    /**********************************************************************
     */
    
    // [datatype-jsr310#16]
    @Test
    public void testDeserializationFromStringAsNumber() throws Exception
    {
        // First, baseline test with floating-point numbers
        Instant inst = Instant.now();
        String json = MAPPER.writer()
                .with(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .with(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .writeValueAsString(inst);
        Instant result = READER.readValue(json);
        assertNotNull(result);
        assertEquals(result, inst);

        // but then quoted as JSON String
        result = READER.readValue("\"%s\"".formatted(json));
        assertNotNull(result);
        assertEquals(result, inst);
    }

    // [datatype-jsr310#79]
    @Test
    public void testRoundTripOfInstantAndJavaUtilDate() throws Exception
    {
        ObjectMapper mapper = newMapperBuilder()
                .configure(DateTimeFeature.WRITE_DATE_TIMESTAMPS_AS_NANOSECONDS, false)
                .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, false)
                .configure(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS, false)
                .build();

        Instant givenInstant = LocalDate.of(2016, 1, 1).atStartOfDay().atZone(ZoneOffset.UTC).toInstant();
        String json = mapper.writeValueAsString(java.util.Date.from(givenInstant));
        Instant actual = mapper.readValue(json, Instant.class);

        assertEquals(givenInstant, actual);
    }

        /*
    /**********************************************************
    /* Tests for empty string handling
    /**********************************************************
     */

    @Test
    public void testDeserializeNullAndEmptyString() throws Exception
    {
        verifyLenientNullAndEmptyString(Instant.class);
        verifyStrictNullAndEmptyString(Instant.class);
    }
    
    /*
    /************************************************************************
    /* Tests for InstantDeserializer.ISO8601_COLONLESS_OFFSET_REGEX
    /************************************************************************
    */
    @Test
    public void testISO8601ColonlessRegex() {
        // finds +0100 as a colonless offset (also with TZ, negative years)
        for (String input : new String[] { "2000-01-01T12:00+0100",
                "2000-01-01T12:00+0100[Europe/Paris]", "-2000-01-01T12:00+0100[Europe/Paris]" }) {
            Matcher matcher = ISO8601_COLONLESS_OFFSET_REGEX.matcher(input);
            assertTrue(matcher.find(), "Matcher finds +0100 as an colonless offset in: "+input);
            assertEquals("+0100", matcher.group(), "Matcher groups +0100 as an colonless offset in: "+input);
        }
        Matcher matcher = ISO8601_COLONLESS_OFFSET_REGEX.matcher("-2000-01-01T12:00+01:00[Europe/Paris]");
        assertFalse(matcher.find(), "Matcher does not find -2000 (years) as an offset without colon");
    }

    // [databind#6133]: StreamReadConstraints should limit numeric string lengths
    // parsed via _fromString to prevent excessive BigDecimal construction.
    // NOTE: values MUST be quoted -- unquoted ones are Number tokens, limits for
    // which are enforced by the streaming parser and not by this deserializer.
    @Test
    public void testNumericStringRespectsStreamReadConstraints() throws Exception
    {
        final int MAX_ALLOWED_LEN = StreamReadConstraints.DEFAULT_MAX_NUM_LEN;

        // Normal epoch seconds as integer should work
        assertNotNull(MAPPER.readValue(q("1234567890"), Instant.class));

        // Normal epoch seconds with decimal should work
        assertNotNull(MAPPER.readValue(q("1234567890.123456789"), Instant.class));

        // A very long integer string (exceeding default 1000-digit limit) should fail
        String longInt = "1".repeat(MAX_ALLOWED_LEN + 1);
        try {
            MAPPER.readValue(q(longInt), Instant.class);
            fail("Should not pass with excessively long integer string");
        } catch (StreamConstraintsException e) {
            verifyException(e, "Date/time value length");
            verifyException(e, "exceeds the maximum allowed");
        }

        // A very long decimal string (exceeding default 1000-char limit) should fail
        String longDecimal = "1234." + "9".repeat(MAX_ALLOWED_LEN);
        try {
            MAPPER.readValue(q(longDecimal), Instant.class);
            fail("Should not pass with excessively long decimal string");
        } catch (StreamConstraintsException e) {
            verifyException(e, "Date/time value length");
            verifyException(e, "exceeds the maximum allowed");
        }
    }
}
