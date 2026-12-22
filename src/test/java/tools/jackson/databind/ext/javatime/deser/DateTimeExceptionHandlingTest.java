package tools.jackson.databind.ext.javatime.deser;

import java.time.*;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;
import tools.jackson.databind.ext.javatime.DateTimeParseException;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for proper wrapping of {@link DateTimeException} and
 * {@link ArithmeticException} into {@link DateTimeParseException} when deserializing
 * java.time types.
 */
public class DateTimeExceptionHandlingTest extends DateTimeTestBase
{
    private final ObjectMapper MAPPER = newMapper();

    /*
    /**********************************************************
    /* Test for LocalDateTime - invalid date
    /**********************************************************
     */

    @Test
    public void testInvalidValuesFromArrayOrNumber() throws Exception
    {
        // values with message verification
        _verifyFail(LocalDateTime.class, "[2023,2,30,12,30]", // February 30 is invalid
                DateTimeParseException.class, DateTimeException.class,
                "Failed to deserialize", "[2023,2,30,12,30]");
        _verifyFail(LocalDate.class, "[2023,2,30]",
                DateTimeParseException.class, DateTimeException.class,
                "Failed to deserialize", "[2023,2,30]");
        _verifyFail(LocalTime.class, "[25,30]", // Hour 25 is invalid
                DateTimeParseException.class, DateTimeException.class, "Failed to deserialize");
        _verifyFail(MonthDay.class, "[2,30]",
                DateTimeParseException.class, DateTimeException.class, "Failed to deserialize");
        _verifyFail(YearMonth.class, "[2023,0]", // Month 0 is invalid
                DateTimeParseException.class, DateTimeException.class, "Failed to deserialize");
        _verifyFail(Year.class, "1000000000", // Year value outside valid range
                DateTimeParseException.class, DateTimeException.class, "Failed to deserialize");

        // others: invalid month, hour, minute
        _verifyFail(LocalDateTime.class, "[2023,13,15,12,30]", DateTimeParseException.class, DateTimeException.class);
        _verifyFail(LocalDateTime.class, "[2023,2,15,25,30]", DateTimeParseException.class, DateTimeException.class);
        _verifyFail(LocalDate.class, "[2023,0,15]", DateTimeParseException.class, DateTimeException.class);
        _verifyFail(LocalTime.class, "[12,60]", DateTimeParseException.class, DateTimeException.class);
        _verifyFail(MonthDay.class, "[13,15]", DateTimeParseException.class, DateTimeException.class);
        _verifyFail(YearMonth.class, "[2023,13]", DateTimeParseException.class, DateTimeException.class);
    }

    @Test
    public void testInvalidValuesFromString() throws Exception
    {
        // February 30, minute 69 are invalid
        _verifyFail(LocalDateTime.class, q("2025-02-30T12:00:00"), DatabindException.class, DateTimeException.class);
        _verifyFail(LocalDate.class, q("2025-02-30"), DatabindException.class, DateTimeException.class);
        _verifyFail(LocalTime.class, q("12:69:00"), DatabindException.class, DateTimeException.class);
    }

    @Test
    public void testArithmeticExceptionFromLargeDecimal() throws Exception
    {
        // Very large decimal (with extremely large scale) that could cause ArithmeticException
        for (Class<?> type : new Class<?>[] { Duration.class, Instant.class }) {
            _verifyFail(type, "7E2147483647", DateTimeParseException.class, ArithmeticException.class,
                    "Failed to deserialize");
        }
    }

    private void _verifyFail(Class<?> type, String json, Class<? extends Exception> excType,
            Class<? extends Exception> causeType, String... msgs)
    {
        Exception e = assertThrows(excType, () -> MAPPER.readerFor(type).readValue(json),
                "Should not pass for "+type.getSimpleName()+" from: "+json);
        assertInstanceOf(causeType, e.getCause(), json);
        for (String msg : msgs) {
            assertThat(e).hasMessageContaining(msg);
        }
    }

}
