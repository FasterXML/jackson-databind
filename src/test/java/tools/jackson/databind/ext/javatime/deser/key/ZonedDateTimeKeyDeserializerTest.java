package tools.jackson.databind.ext.javatime.deser.key;

import java.time.ZonedDateTime;
import java.util.Map;

import org.junit.jupiter.api.Test;

import tools.jackson.core.type.TypeReference;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ext.javatime.DateTimeTestBase;

import static org.junit.jupiter.api.Assertions.*;

// for [modules-java8#306]
public class ZonedDateTimeKeyDeserializerTest
    extends DateTimeTestBase
{
    private final ObjectMapper MAPPER = newMapper();
    private final TypeReference<Map<ZonedDateTime, String>> MAP_TYPE_REF
        = new TypeReference<Map<ZonedDateTime, String>>() {};

    @Test
    public void zonedDateTimeKeysCanBeDeserialized() throws Exception {
        // Instant style, with zone name, with place name, with offset
        _verify("2015-07-24T12:23:34.184Z", "2015-07-24T12:23:34.184Z");
        _verify("2015-07-24T12:23:34.184Z[UTC]", "2015-07-24T12:23:34.184Z[UTC]");
        _verify("2015-07-24T12:23:34.184Z[Europe/London]", "2015-07-24T13:23:34.184+01:00[Europe/London]");
        _verify("2015-07-24T12:23:34.184+02:00", "2015-07-24T12:23:34.184+02:00");
    }

    private void _verify(String input, String expected) throws Exception {
        Map<ZonedDateTime, String> map = MAPPER.readValue(getMap(input), MAP_TYPE_REF);
        Map.Entry<ZonedDateTime, String> entry = map.entrySet().iterator().next();
        assertEquals(expected, entry.getKey().toString(), input);
    }

    private static String getMap(String input) {
        return "{\"" + input + "\": \"This is a string\"}";
    }
}
