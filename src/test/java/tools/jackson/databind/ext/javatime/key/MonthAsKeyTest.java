package tools.jackson.databind.ext.javatime.key;

import java.time.Month;
import java.util.EnumMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;

import static org.junit.jupiter.api.Assertions.*;

public class MonthAsKeyTest extends DateTimeTestBase
{
    private final ObjectMapper MAPPER = newMapper();

    private final ObjectMapper ONE_BASED_INDEX_MAPPER = mapperBuilder()
            .enable(EnumFeature.WRITE_ENUM_KEYS_USING_INDEX)
            .enable(DateTimeFeature.ONE_BASED_MONTHS)
            .build();

    private final ObjectMapper ZERO_BASED_INDEX_MAPPER = mapperBuilder()
            .enable(EnumFeature.WRITE_ENUM_KEYS_USING_INDEX)
            .disable(DateTimeFeature.ONE_BASED_MONTHS)
            .build();

    @Test
    void nameAsKey() throws Exception
    {
        assertEquals(mapAsString("NOVEMBER", "test"),
                MAPPER.writeValueAsString(asMap(Month.NOVEMBER, "test")));
        _verifyRoundTrip(MAPPER);
    }

    // Index was always zero-based, so NOVEMBER was read back as OCTOBER
    @Test
    void oneBasedIndexAsKey() throws Exception
    {
        assertEquals(mapAsString("11", "test"),
                ONE_BASED_INDEX_MAPPER.writeValueAsString(asMap(Month.NOVEMBER, "test")));
        // same index as when written as value
        assertEquals("11", ONE_BASED_INDEX_MAPPER.writeValueAsString(Month.NOVEMBER));
        _verifyRoundTrip(ONE_BASED_INDEX_MAPPER);
    }

    @Test
    void zeroBasedIndexAsKey() throws Exception
    {
        assertEquals(mapAsString("10", "test"),
                ZERO_BASED_INDEX_MAPPER.writeValueAsString(asMap(Month.NOVEMBER, "test")));
        assertEquals("10", ZERO_BASED_INDEX_MAPPER.writeValueAsString(Month.NOVEMBER));
        _verifyRoundTrip(ZERO_BASED_INDEX_MAPPER);
    }

    private void _verifyRoundTrip(ObjectMapper mapper) throws Exception
    {
        Map<Month, String> input = new EnumMap<>(Month.class);
        for (Month month : Month.values()) {
            input.put(month, month.name());
        }
        String json = mapper.writeValueAsString(input);

        assertEquals(input, mapper.readValue(json, new TypeReference<Map<Month, String>>() { }));
        assertEquals(input, mapper.readValue(json, new TypeReference<EnumMap<Month, String>>() { }));
    }
}
