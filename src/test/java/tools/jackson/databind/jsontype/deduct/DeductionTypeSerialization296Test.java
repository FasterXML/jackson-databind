package tools.jackson.databind.jsontype.deduct;

import java.time.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;

import static org.junit.jupiter.api.Assertions.*;

// for [modules-java8#296]: problem with `JsonTypeInfo.Id.DEDUCTION`
public class DeductionTypeSerialization296Test extends DateTimeTestBase
{
    static class Wrapper {
        @JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION)
        public Object value;

        public Wrapper(Object value) {
            this.value = value;
        }
    }

    private final ObjectMapper MAPPER = mapperBuilder()
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    @Test
    public void testJavaTimeTypes() throws Exception
    {
        _verify(LocalDate.of(1986, Month.JANUARY, 17), "1986-01-17");
        _verify(LocalDateTime.of(2013, Month.AUGUST, 21, 9, 22, 0, 57), "2013-08-21T09:22:00.000000057");
        _verify(LocalTime.of(9, 22, 57), "09:22:57");
        _verify(MonthDay.of(Month.JANUARY, 17), "--01-17");
        _verify(OffsetTime.of(15, 43, 0, 0, ZoneOffset.of("+0300")), "15:43+03:00");
        _verify(YearMonth.of(1986, Month.JANUARY), "1986-01");
        _verify(ZoneId.of("America/Denver"), "America/Denver");
    }

    private void _verify(Object value, String exp) throws Exception
    {
        assertEquals(a2q("{'value':'"+exp+"'}"),
                MAPPER.writeValueAsString(new Wrapper(value)),
                "Serialization of "+value.getClass().getSimpleName());
    }
}
