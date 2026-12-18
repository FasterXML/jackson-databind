package tools.jackson.databind.ext.javatime.deser;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetTime;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.DatabindException;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;

import static org.junit.jupiter.api.Assertions.*;

// [databind#6650]: negative fraction in array form must fail, not wrap around
public class NegativeFractionArray6650Test extends DateTimeTestBase
{
    private final ObjectReader MILLIS_READER = newMapper().reader()
            .without(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS);

    @Test
    public void testLocalDateTime() throws Exception
    {
        assertThrows(DatabindException.class, () -> MILLIS_READER.forType(LocalDateTime.class)
                .readValue("[2020,1,1,0,0,0,-4000]"));
        assertThrows(DatabindException.class, () -> MILLIS_READER.forType(LocalDateTime.class)
                .readValue("[2020,1,1,0,0,0,-1]"));
        assertEquals(LocalDateTime.of(2020, 1, 1, 0, 0, 0, 400_000_000),
                MILLIS_READER.forType(LocalDateTime.class).readValue("[2020,1,1,0,0,0,400]"));
    }

    @Test
    public void testLocalTime() throws Exception
    {
        assertThrows(DatabindException.class, () -> MILLIS_READER.forType(LocalTime.class)
                .readValue("[0,0,0,-4000]"));
        assertEquals(LocalTime.of(0, 0, 0, 400_000_000),
                MILLIS_READER.forType(LocalTime.class).readValue("[0,0,0,400]"));
    }

    @Test
    public void testOffsetTime() throws Exception
    {
        assertThrows(DatabindException.class, () -> MILLIS_READER.forType(OffsetTime.class)
                .readValue("[0,0,0,-4000,\"Z\"]"));
    }
}
