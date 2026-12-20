package tools.jackson.databind.ext.javatime.deser;

import java.time.Month;
import java.time.MonthDay;
import java.time.temporal.TemporalAccessor;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.core.type.TypeReference;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;
import tools.jackson.databind.ext.javatime.MockObjectConfiguration;

import static org.junit.jupiter.api.Assertions.*;

public class MonthDayDeserTest extends DateTimeTestBase
{
    private final ObjectMapper MAPPER = newMapper();
    private final ObjectReader READER = MAPPER.readerFor(MonthDay.class);
    private final TypeReference<Map<String, MonthDay>> MAP_TYPE_REF = new TypeReference<Map<String, MonthDay>>() { };

    static class Wrapper {
        @JsonFormat(pattern="MM/dd")
        public MonthDay value;

        public Wrapper(MonthDay v) { value = v; }
        public Wrapper() { }
    }

    static class WrapperAsArray {
        @JsonFormat(shape = JsonFormat.Shape.ARRAY)
        public MonthDay value;

        public WrapperAsArray(MonthDay v) { value = v; }
        public WrapperAsArray() { }
    }

    
    @Test
    public void testDeserializationAsString() throws Exception
    {
        expectSuccess(MonthDay.of(Month.JANUARY, 1), "'--01-01'");
        assertEquals(MonthDay.of(Month.JANUARY, 17), MAPPER.readValue("\"--01-17\"", MonthDay.class));
        assertEquals(MonthDay.of(Month.AUGUST, 21), MAPPER.readValue("\"--08-21\"", MonthDay.class));

        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> READER.readValue(q("notamonthday")));
        verifyException(e, "Cannot deserialize value of type `java.time.MonthDay` from String");
    }

    @Test
    public void testDeserializationAsArray() throws Throwable
    {
        // expecting array-of-ints, by default
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> read("['--01-01']"));
        verifyException(e, "Unexpected token");

        // since 2.10, empty array taken as `null`
        assertNull(READER.readValue("[]"));
        final ObjectReader unwrapping = READER.with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS);
        assertNull(unwrapping.readValue("[]"));

        // but may be enabled
        expect(MonthDay.of(Month.JANUARY, 1), unwrapping.readValue(a2q("['--01-01']")));
        assertNull(unwrapping.with(DeserializationFeature.ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT)
                .readValue("[]"));
    }

    @Test
    public void testDeserializationWithTypeInfo01() throws Exception
    {
        final ObjectMapper mapper = mapperBuilder()
            .addMixIn(TemporalAccessor.class, MockObjectConfiguration.class)
            .build();
        MonthDay monthDay = MonthDay.of(Month.NOVEMBER, 5);
        TemporalAccessor value = mapper.readValue("[\"" + MonthDay.class.getName() + "\",\"--11-05\"]", TemporalAccessor.class);
        assertEquals(monthDay, value, "The value is not correct.");
    }

    @Test
    public void testFormatAnnotation() throws Exception
    {
        final Wrapper input = new Wrapper(MonthDay.of(12, 28));
        String json = MAPPER.writeValueAsString(input);
        assertEquals("{\"value\":\"12/28\"}", json);
        assertEquals(input.value, MAPPER.readValue(json, Wrapper.class).value);

        // and as array
        final WrapperAsArray input2 = new WrapperAsArray(MonthDay.of(12, 28));
        json = MAPPER.writeValueAsString(input2);
        assertEquals("{\"value\":[12,28]}", json);
        // 13-May-2019, tatu: [modules-java#107] not fully implemented so can't yet test
        assertEquals(input2.value, MAPPER.readValue(json, WrapperAsArray.class).value);
    }

    /*
    /**********************************************************
    /* Tests for empty string handling
    /**********************************************************
     */

    // minor changes in 2.12
    @Test
    public void testDeserializeFromEmptyString() throws Exception
    {
        final String key = "monthDay";

        // First: by default, lenient, so empty String fine
        final ObjectReader objectReader = MAPPER.readerFor(MAP_TYPE_REF);

        String doc = MAPPER.writeValueAsString(asMap(key, null));
        Map<String, MonthDay> actualMapFromNullStr = objectReader.readValue(doc);
        assertNull(actualMapFromNullStr.get(key));

        doc = MAPPER.writeValueAsString(asMap(key, ""));
        assertNotNull(objectReader.readValue(doc));

        // But can make strict:
        final ObjectMapper strictMapper = mapperBuilder()
                .withConfigOverride(MonthDay.class, o -> o.setFormat(
                        JsonFormat.Value.forLeniency(false)))
        .build();
        doc = strictMapper.writeValueAsString(asMap("date", ""));
        try {
            strictMapper.readerFor(MAP_TYPE_REF)
                    .readValue(doc);
            fail("Should not pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "not allowed because 'strict' mode set for");
        }
    }

    private void expectSuccess(Object exp, String aposJson) throws Exception {
        final MonthDay value = read(aposJson);
        notNull(value);
        expect(exp, value);
    }

    private MonthDay read(final String aposJson) throws Exception {
        return READER.readValue(a2q(aposJson));
    }

    private static void notNull(Object value) {
        assertNotNull(value, "The value should not be null.");
    }

    private static void expect(Object exp, Object value) {
        assertEquals(exp,  value, "The value is not correct.");
    }
}
