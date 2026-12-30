package tools.jackson.databind.ext.javatime.deser;

import java.math.BigInteger;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAmount;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonFormat.Feature;


import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.ext.javatime.DateTimeParseException;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;

import static org.junit.jupiter.api.Assertions.*;

public class DurationDeserTest extends DateTimeTestBase
{
    private final ObjectReader READER = newMapper().readerFor(Duration.class);


    final static class Wrapper {
        public Duration value;

        public Wrapper() { }
        public Wrapper(Duration v) { value = v; }
    }

    static class WrapperWithReadTimestampsAsNanosDisabled {
        @JsonFormat(
            without=Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public Duration value;

        public WrapperWithReadTimestampsAsNanosDisabled() { }
        public WrapperWithReadTimestampsAsNanosDisabled(Duration v) { value = v; }
    }

    static class WrapperWithReadTimestampsAsNanosEnabled {
        @JsonFormat(
            with=Feature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS
        )
        public Duration value;

        public WrapperWithReadTimestampsAsNanosEnabled() { }
        public WrapperWithReadTimestampsAsNanosEnabled(Duration v) { value = v; }
    }

    @Test
    public void testDeserializationAsFloat() throws Exception
    {
        for (boolean nanos : new boolean[] { true, false }) {
            ObjectReader r = nanos ? READER.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS)
                    : READER.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
            assertEquals(Duration.ofSeconds(60L, 0), r.readValue("60.0"), "nanos: "+nanos);
            assertEquals(Duration.ofSeconds(13498L, 8374), r.readValue("13498.000008374"), "nanos: "+nanos);
        }
    }

    @Test
    public void testDeserializationAsFloatEdgeCases() throws Exception
    {
        final ObjectReader r = READER.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        // upper-bound of Duration
        Duration value = r.readValue(Long.MAX_VALUE + ".999999999");
        assertEquals(Long.MAX_VALUE, value.getSeconds());
        assertEquals(999999999, value.getNano());

        // lower-bound of Duration
        value = r.readValue(Long.MIN_VALUE + ".0");
        assertEquals(Long.MIN_VALUE, value.getSeconds());
        assertEquals(0, value.getNano());

        // Duration can't go this low
        DateTimeParseException dpe = assertThrows(DateTimeParseException.class,
                () -> r.readValue(Long.MIN_VALUE + ".1"));
        assertInstanceOf(ArithmeticException.class, dpe.getCause());
    }

    // Values outside of `long` range used to silently wrap around (keeping only
    // the lower 64 bits), or result in zero at or above 1e64
    @Test
    public void deserializationAsFloatOutOfLongRange() throws Exception
    {
        _verifyOutOfRange(BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE) + ".0");
        _verifyOutOfRange(BigInteger.valueOf(Long.MIN_VALUE).subtract(BigInteger.ONE) + ".0");
        _verifyOutOfRange("18446744073709551617.5");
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
        final ObjectReader r = READER.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        for (String input : new String[] { "1e-10000000", "-1e-10000000" }) {
            assertEquals(0, r.<Duration>readValue(input).getSeconds(), input);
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
        final ObjectReader r = READER.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        assertEquals(Duration.ZERO, r.readValue("0e20"));
        assertEquals(Duration.ZERO, r.readValue("-0e100"));
    }

    private void _verifyOutOfRange(String input)
    {
        final ObjectReader r = READER.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        DateTimeParseException e = assertThrows(DateTimeParseException.class,
                () -> r.readValue(input), input);
        assertInstanceOf(ArithmeticException.class, e.getCause(), input);
    }

    @Test
    public void testDeserializationAsInt() throws Exception
    {
        ObjectReader r = READER.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        assertEquals(Duration.ofSeconds(60L, 0), r.readValue("60"));
        assertEquals(Duration.ofSeconds(13498L, 0), r.readValue("13498"));
        r = READER.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);
        assertEquals(Duration.ofSeconds(60L, 0), r.readValue("60000"));
        assertEquals(Duration.ofSeconds(13498L, 0), r.readValue("13498000"));

        // and via per-property `@JsonFormat` overrides
        WrapperWithReadTimestampsAsNanosEnabled actual = newMapper()
                .readerFor(WrapperWithReadTimestampsAsNanosEnabled.class)
                .readValue(wrapperPayload(13498));
        assertEquals(Duration.ofSeconds(13498L, 0), actual.value);
        WrapperWithReadTimestampsAsNanosDisabled actual2 = newMapper()
                .readerFor(WrapperWithReadTimestampsAsNanosDisabled.class)
                .readValue(wrapperPayload(13498000));
        assertEquals(Duration.ofSeconds(13498L, 0), actual2.value);
    }

    @Test
    public void testDeserializationAsString() throws Exception
    {
        for (Duration exp : new Duration[] { Duration.ofSeconds(60L, 0), Duration.ofSeconds(13498L, 8374) }) {
            assertEquals(exp, READER.readValue('"' + exp.toString() + '"'));
        }
        assertNull(READER.readValue("\"   \""), "The value should be null.");
    }

    @Test
    public void testDeserializationWithTypeInfo() throws Exception
    {
        final String prefix = "[\"" + Duration.class.getName() + "\",";
        final ObjectReader r = newMapperBuilder()
                .addMixIn(TemporalAmount.class, MockObjectConfiguration.class)
                .build()
                .readerFor(TemporalAmount.class);
        _verifyTyped(Duration.ofSeconds(13498L, 8374),
                r.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS), prefix + "13498.000008374]");
        _verifyTyped(Duration.ofSeconds(13498L),
                r.with(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS), prefix + "13498]");
        _verifyTyped(Duration.ofSeconds(13498L, 837000000),
                r.without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS), prefix + "13498837]");
        Duration duration = Duration.ofSeconds(13498L, 8374);
        _verifyTyped(duration, r, prefix + '"' + duration.toString() + "\"]");
    }

    private void _verifyTyped(Duration exp, ObjectReader r, String json) throws Exception
    {
        TemporalAmount value = r.readValue(json);
        assertInstanceOf(Duration.class, value, json);
        assertEquals(exp, value, json);
    }

    @Test
    public void testDeserializationAsArray() throws Exception {
        Duration exp = Duration.ofSeconds(13498L, 8374);
        final String arrayJson = "[\"" + exp.toString() + "\"]";
        // disabled by default
        for (String json : new String[] { arrayJson, "[]" }) {
            MismatchedInputException e = assertThrows(MismatchedInputException.class,
                    () -> READER.readValue(json));
            verifyException(e, "Cannot deserialize value of type `java.time.Duration` from Array value");
        }
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> READER.with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS).readValue("[]"));
        verifyException(e, "Cannot deserialize value of type `java.time.Duration` from Array value");

        // but may be enabled
        Duration value = READER.with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .readValue(arrayJson);
        assertEquals(exp, value);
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
        verifyLenientNullAndEmptyString(Duration.class);
        verifyStrictNullAndEmptyString(Duration.class);
    }

    /*
    /**********************************************************
    /* Tests for custom patterns (modules-java8#184)
    /**********************************************************
     */

    @Test
    public void shouldDeserializeInUnit_whenUnitAsPattern_andValueIsInteger() throws Exception {
        for (ChronoUnit unit : new ChronoUnit[] { ChronoUnit.NANOS, ChronoUnit.MICROS,
                ChronoUnit.MILLIS, ChronoUnit.SECONDS, ChronoUnit.MINUTES, ChronoUnit.HOURS,
                ChronoUnit.HALF_DAYS, ChronoUnit.DAYS }) {
            Wrapper wrapper = _mapperForPatternOverride(unit.name()).readerFor(Wrapper.class)
                    .readValue(wrapperPayload(25));
            assertEquals(Duration.of(25, unit), wrapper.value, unit.name());
        }
    }

    @Test
    public void shouldIgnoreUnitPattern_whenValueIsFloatOrString() throws Exception {
        ObjectReader reader = _mapperForPatternOverride("MINUTES").readerFor(Wrapper.class);
        Wrapper wrapper = reader.readValue(wrapperPayload(25.5));
        assertEquals(Duration.parse("PT25.5S"),  wrapper.value);

        wrapper = reader.readValue("{\"value\":\"PT25S\"}");
        assertEquals(Duration.parse("PT25S"),  wrapper.value);
    }

    @Test
    public void shouldFailForInvalidPattern() throws Exception {
        ObjectMapper mapper = _mapperForPatternOverride("Nanos");
        ObjectReader reader = mapper.readerFor(Wrapper.class);

        try {
            /*Wrapper wrapper =*/ reader.readValue(wrapperPayload(25));
            fail("Should not allow invalid 'pattern'");
        } catch (InvalidDefinitionException e) {
            verifyException(e, "Bad 'pattern' definition (\"Nanos\")");
            verifyException(e, "expected one of [");
        }
    }

    private String wrapperPayload(Number number) {
        return "{\"value\":" + number + "}";
    }

    private ObjectMapper _mapperForPatternOverride(String patternStr) {
        return mapperBuilder()
                .withConfigOverride(Duration.class,
                        o -> o.setFormat(JsonFormat.Value.forPattern(patternStr)))
                .build();
    }
}
