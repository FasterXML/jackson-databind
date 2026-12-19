package tools.jackson.databind.ext.javatime.deser;

import java.io.IOException;
import java.time.Month;
import java.time.YearMonth;

import org.junit.jupiter.api.Test;



import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;

import static org.junit.jupiter.api.Assertions.*;

public class YearMonthDeserTest extends DateTimeTestBase
{
    private final ObjectMapper MAPPER = newMapper();
    private final ObjectReader READER = MAPPER.readerFor(YearMonth.class);

    @Test
    public void testDeserializationAsString() throws Exception
    {
        assertEquals(YearMonth.of(2000, Month.JANUARY), read("'2000-01'"));

        InvalidFormatException e = assertThrows(InvalidFormatException.class,
                () -> read(q("notayearmonth")));
        verifyException(e, "could not be parsed");
    }

    @Test
    public void testDeserializationAsArray() throws Exception
    {
        // disabled by default
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> read("['2000-01']"));
        verifyException(e,
"Unexpected token (`JsonToken.VALUE_STRING`), expected `JsonToken.VALUE_NUMBER_INT`");
        // empty array works even without the feature enabled
        assertNull(read("[]"));

        // but may be enabled
        YearMonth value = READER.with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .readValue(a2q("['2000-01']"));
        assertEquals(YearMonth.of(2000, Month.JANUARY), value);
        assertNull(READER.with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS,
                DeserializationFeature.ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT)
            .readValue( "[]"));
    }

    // [modules-java8#249]
    @Test
    public void testYearAbove10k() throws Exception
    {
        YearMonth input = YearMonth.of(10000, 1);
        String json = MAPPER.writer()
                .without(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .writeValueAsString(input);
        YearMonth result = READER.readValue(json);
        assertEquals(input, result);
    }

    /*
    /**********************************************************
    /* Tests for empty string handling
    /**********************************************************
     */

    @Test
    public void testDeserializeNullAndEmptyString() throws Exception
    {
        verifyLenientNullAndEmptyString(YearMonth.class);
        verifyStrictNullAndEmptyString(YearMonth.class);
    }

    private YearMonth read(final String json) throws IOException {
        return READER.readValue(a2q(json));
    }
}
