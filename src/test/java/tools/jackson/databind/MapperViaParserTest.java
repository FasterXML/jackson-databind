package tools.jackson.databind;

import org.junit.jupiter.api.Test;

import tools.jackson.core.*;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.core.json.JsonWriteFeature;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class MapperViaParserTest
    extends DatabindTestUtil
{
    static class Pojo
    {
        int _x;

        public void setX(int x) { _x = x; }
    }

    /*
    /********************************************************
    /* Unit tests
    /********************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void testPojoReadingOk() throws Exception
    {
        try (JsonParser p = MAPPER.createParser(a2q("{ 'x' : 9 }"))) {
            assertEquals(9, p.readValueAs(Pojo.class)._x);
        }
        try (JsonParser p = MAPPER.createParser(a2q("{ 'x' : 7 }"))) {
            assertEquals(7, p.<Pojo>readValueAs(new TypeReference<Pojo>() { })._x);
        }
        try (JsonParser p = MAPPER.createParser(a2q("{ 'x' : 42 }"))) {
            assertEquals(42, p.<Pojo>readValueAs(MAPPER.constructType(Pojo.class))._x);
        }
    }

    @Test
    public void testTreeReadingOk() throws Exception
    {
        final String JSON = a2q("{ 'x' : 9 }");
        try (JsonParser p = MAPPER.createParser(JSON)) {
            JsonNode tree = p.readValueAsTree();
            assertEquals(MAPPER.createObjectNode().put("x", 9), tree);
        }
    }

    // // // Misc other tests

    @Test
    public void testEscapingUsingMapper() throws Exception
    {
        ObjectMapper mapper = JsonMapper.builder(JsonFactory.builder()
                .enable(JsonWriteFeature.ESCAPE_NON_ASCII).build())
                .build();
        final String json = mapper.writeValueAsString(String.valueOf((char) 258));
        assertEquals(q("\\u0102"), json);
    }
}
