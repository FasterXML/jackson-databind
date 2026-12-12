package tools.jackson.databind.ext.javatime.deser;

import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

public class MonthDeserializerTest extends DateTimeTestBase
{
    static class Wrapper {
        public Month value;

        public Wrapper(Month v) { value = v; }
        public Wrapper() { }
    }

    static class WrapperWithFormat {
        @JsonFormat(pattern = "MMM", locale = "en")
        public Month value;
    }

    record Estimate(
            @JsonFormat(with = JsonFormat.Feature.ACCEPT_CASE_INSENSITIVE_VALUES)
            Month month) { }

    record StrictEstimate(
            @JsonFormat(without = JsonFormat.Feature.ACCEPT_CASE_INSENSITIVE_VALUES)
            Month month) { }

    private final ObjectMapper MAPPER = newMapper();

    @Test
    public void testDeserializationAsString() throws Exception
    {
        for (Month month : Month.values()) {
            assertEquals(month, readerForOneBased().readValue("\"" + month.getValue() + '"'), month.name());
            assertEquals(month, readerForZeroBased().readValue("\"" + month.ordinal() + '"'), month.name());
            assertEquals(month, readerForOneBased().readValue("\"" + month.name() + '"'), month.name());
            assertEquals(month, readerForZeroBased().readValue("\"" + month.name() + '"'), month.name());
        }
        assertEquals(Month.SEPTEMBER, readerForZeroBased().readValue("\"8\""));
        assertEquals(Month.AUGUST, readerForOneBased().readValue("\"8\""));

        // Whitespace around month name or numeric value should be trimmed
        assertEquals(Month.JANUARY, readerForOneBased().readValue("\" JANUARY \""));
        assertEquals(Month.JUNE, readerForOneBased().readValue("\" 6 \""));
    }

    @Test
    public void testBadDeserializationAsString() {
        for (String monthSpec : new String[] { "notamonth", "JANUAR", "march" }) {
            assertError(readerForOneBased(), q(monthSpec), InvalidFormatException.class,
                    "Cannot deserialize value of type `java.time.Month` from String \""
                    + monthSpec + "\": not one of known `Month` values:");
        }
        for (String monthSpec : new String[] { "0", "13" }) {
            assertError(readerForOneBased(), q(monthSpec), InvalidFormatException.class,
                    "month number outside 1-12");
        }
        for (String monthSpec : new String[] { "12", "-1", "100" }) {
            assertError(readerForZeroBased(), q(monthSpec), InvalidFormatException.class,
                    "month number outside 0-11");
        }
    }

    @Test
    public void testDeserializationAsInt() throws Exception
    {
        for (Month month : Month.values()) {
            assertEquals(month, readerForZeroBased().readValue(String.valueOf(month.ordinal())), month.name());
            assertEquals(month, readerForOneBased().readValue(String.valueOf(month.getValue())), month.name());
        }
        for (int invalidValue : new int[] {-1, 12, 13, 100}) {
            assertError(readerForZeroBased(), String.valueOf(invalidValue),
                    MismatchedInputException.class, "month number outside 0-11 range");
        }
        for (int invalidValue : new int[] {0, -1, 13, 100}) {
            assertError(readerForOneBased(), String.valueOf(invalidValue),
                    MismatchedInputException.class, "month number outside 1-12 range");
        }
    }

    @Test
    public void testDeserializationWithTypeInfo() throws Exception
    {
        ObjectMapper mapper = JsonMapper.builder()
            .addMixIn(TemporalAccessor.class, MockObjectConfiguration.class)
            .enable(DateTimeFeature.ONE_BASED_MONTHS)
            .build();
        assertEquals(Month.NOVEMBER, mapper.readValue("[\"java.time.Month\",11]", TemporalAccessor.class));

        mapper = JsonMapper.builder()
                .addMixIn(TemporalAccessor.class, MockObjectConfiguration.class)
                .disable(DateTimeFeature.ONE_BASED_MONTHS)
                .build();
        assertEquals(Month.DECEMBER, mapper.readValue("[\"java.time.Month\",\"11\"]", TemporalAccessor.class));
    }

    @Test
    public void testFormatAnnotation() throws Exception
    {
        Wrapper output = readerForZeroBased()
                .forType(Wrapper.class)
                .readValue("{\"value\":\"11\"}");
        assertEquals(Month.DECEMBER, output.value);

        output = readerForOneBased()
                .forType(Wrapper.class)
                .readValue("{\"value\":\"11\"}");
        assertEquals(Month.NOVEMBER, output.value);
    }

    /*
    /**********************************************************************
    /* Tests for empty string handling
    /**********************************************************************
     */

    @Test
    public void testDeserializeFromEmptyString() throws Exception
    {
        // Nulls are handled in general way, not by deserializer so they are ok
        Month m = MAPPER.readerFor(Month.class).readValue(" null ");
        assertNull(m);

        // Although coercion from empty String not enabled for Enums by default,
        // it IS for Scalars (when `MapperFeature.ALLOW_COERCION_OF_SCALARS` enabled
        // which it is by default). So need to disable it here:
        // (we no longer consider `Month` as LogicalType.Enum but LogicalType.DateTime)
        ObjectMapper strictMapper = mapperBuilder()
                .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                .build();
        assertError(strictMapper.readerFor(Month.class), "\"\"",
                MismatchedInputException.class, "Cannot coerce empty String");

        // But can allow coercion of empty String to, say, null
        ObjectMapper emptyStringMapper = mapperBuilder()
                .withCoercionConfig(Month.class,
                        h -> h.setCoercion(CoercionInputShape.EmptyString, CoercionAction.AsNull))
                .build();
        m = emptyStringMapper.readerFor(Month.class).readValue("\"\"");
        assertNull(m);
    }

    /*
    /**********************************************************************
    /* Tests for array handling
    /**********************************************************************
     */

    @Test
    public void testDeserializationAsArray() throws Exception
    {
        // [databind#5957]: Empty array now requires ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT to return null
        assertError(readerForOneBased(), "[]", MismatchedInputException.class, "Cannot deserialize");
        ObjectMapper mapper = newMapper().rebuild()
                .enable(DeserializationFeature.ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT).build();
        assertNull(mapper.readerFor(Month.class).readValue("[]"));

        // [databind#5957]: Single-element arrays now require UNWRAP_SINGLE_VALUE_ARRAYS;
        // multi-element arrays, or other scalars within arrays rejected as Array-token mismatch
        for (String json : new String[] { "[3]", "[1, 2]", "[true]", "[\"JANUARY\"]", "[1.5]", "[{}]" }) {
            assertError(readerForOneBased(), json, MismatchedInputException.class, "from Array value");
        }
        assertError(readerForZeroBased(), "[3]", MismatchedInputException.class, "from Array value");

        // but work with UNWRAP_SINGLE_VALUE_ARRAYS
        ObjectReader r = readerForOneBased()
                .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS);
        assertEquals(Month.MARCH, r.readValue("[3]"));
        assertEquals(Month.JANUARY, r.readValue("[\"JANUARY\"]"));
        assertEquals(Month.MAY, r.readValue("[\"5\"]"));

        // More than one string with UNWRAP_SINGLE_VALUE_ARRAYS should fail
        assertError(MAPPER.readerFor(Month.class)
                    .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS),
            "[\"JANUARY\", \"FEBRUARY\"]", MismatchedInputException.class, "Attempted to unwrap");
    }

    /*
    /**********************************************************************
    /* Tests for numeric/unexpected tokens
    /**********************************************************************
     */

    @Test
    public void testDeserializationFromNumber() throws Exception
    {
        assertEquals(Month.FEBRUARY, readerForZeroBased().readValue("1"));
        assertEquals(Month.JANUARY, readerForOneBased().readValue("1"));
    }

    @Test
    public void testDeserializationFromUnexpectedToken() throws Exception
    {
        // Bare boolean, float should be handled as unexpected token;
        // Object without scalar extraction should fail
        assertError(readerForOneBased(), "true", MismatchedInputException.class,
                "Unexpected token (VALUE_TRUE)");
        assertError(readerForOneBased(), "1.5", MismatchedInputException.class,
                "Unexpected token (VALUE_NUMBER_FLOAT)");
        assertError(readerForOneBased(), "{}", MismatchedInputException.class,
                "Unexpected token (START_OBJECT)");
    }

    /*
    /**********************************************************************
    /* Tests for custom DateTimeFormatter
    /**********************************************************************
     */

    static class WrapperWithFullMonthFormat {
        @JsonFormat(pattern = "MMMM", locale = "en")
        public Month value;
    }

    @Test
    public void testDeserializationWithCustomFormat() throws Exception
    {
        assertEquals(Month.JANUARY, MAPPER.readValue("{\"value\":\"Jan\"}", WrapperWithFormat.class).value);
        assertEquals(Month.MARCH, MAPPER.readValue("{\"value\":\"Mar\"}", WrapperWithFormat.class).value);
        assertError(MAPPER.readerFor(WrapperWithFormat.class), "{\"value\":\"NotAMonth\"}",
                InvalidFormatException.class, "could not be parsed");

        WrapperWithFullMonthFormat result = MAPPER.readValue(
                "{\"value\":\"January\"}", WrapperWithFullMonthFormat.class);
        assertEquals(Month.JANUARY, result.value);
    }

    // [databind#6178]
    @Test
    public void testDeserializationWithCaseInsensitiveValues() throws Exception
    {
        for (String input : new String[] {"JANUARY", "January", "january"}) {
            Estimate result = MAPPER.readValue("{\"month\":\"" + input + "\"}", Estimate.class);
            assertEquals(Month.JANUARY, result.month(), input);
        }

        // neither global setting enabled -> still strict
        assertThrows(InvalidFormatException.class,
                () -> MAPPER.readValue("\"January\"", Month.class));

        // `Month` is an `Enum` so Enum-specific setting applies too; and in both
        // cases may be disabled per-property
        for (MapperFeature f : new MapperFeature[] { MapperFeature.ACCEPT_CASE_INSENSITIVE_VALUES,
                MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS }) {
            ObjectMapper mapper = JsonMapper.builder()
                    .enable(f)
                    .build();
            assertEquals(Month.JANUARY, mapper.readValue("\"january\"", Month.class), f.name());
            assertThrows(InvalidFormatException.class,
                    () -> mapper.readValue("{\"month\":\"January\"}", StrictEstimate.class), f.name());
        }
    }

    /*
    /**********************************************************************
    /* Tests for leniency settings
    /**********************************************************************
     */

    @Test
    public void testWithLeniencyOrFormatCreatesNewInstance() throws Exception
    {
        MonthDeserializer original = MonthDeserializer.INSTANCE;
        MonthDeserializer strict = original.withLeniency(false);
        assertNotSame(original, strict);
        assertFalse(strict.isLenient());

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM");
        MonthDeserializer withFormatter = original.withDateFormat(formatter);
        assertNotSame(original, withFormatter);
    }

    private static void assertError(ObjectReader r, String json,
            Class<? extends Throwable> expectedException, String expectedMessage) {
        Throwable e = assertThrows(expectedException, () -> r.readValue(json),
                "Expecting failure for input: "+json);
        if (e.getMessage() == null || !e.getMessage().contains(expectedMessage)) {
            fail("Expecting exception with message containing: '%s' for input %s, but the actual error message was:'%s'"
                    .formatted(expectedMessage, json, e.getMessage()));
        }
    }

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */

    private ObjectReader readerForZeroBased() {
        return MAPPER
                .readerFor(Month.class)
                .without(DateTimeFeature.ONE_BASED_MONTHS);
    }

    private ObjectReader readerForOneBased() {
        return MAPPER
            .readerFor(Month.class)
            .with(DateTimeFeature.ONE_BASED_MONTHS);
    }
}
