package tools.jackson.databind.format;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

class RawMapEntryPOJO6366Test extends DatabindTestUtil
{
    @JsonFormat(shape = JsonFormat.Shape.POJO)
    interface AsPOJO { }

    @SuppressWarnings("rawtypes")
    static class PojoFormatHolder {
        @JsonFormat(shape = JsonFormat.Shape.POJO)
        public Map.Entry entry;
    }

    @SuppressWarnings("rawtypes")
    static class NaturalFormatHolder {
        @JsonFormat(shape = JsonFormat.Shape.NATURAL)
        public Map.Entry entry;
    }

    private final ObjectMapper MAPPER = jsonMapperBuilder()
            .withConfigOverride(Map.Entry.class,
                    o -> o.setFormat(JsonFormat.Value.forShape(JsonFormat.Shape.POJO)))
            .build();

    @Test
    void rawEntryUsesUntypedKeyAndValue() throws Exception {
        final String json = """
                {"key":"answer","value":42}
                """;
        _verifyEntry(MAPPER.readValue(json, Map.Entry.class), "answer", 42);

        // retains structured values
        _verifyEntry(MAPPER.readValue("""
                {"key":[1,2],"value":{"nested":true}}
                """, Map.Entry.class), List.of(1, 2), Map.of("nested", true));

        // and can use POJO mix-in instead of config override
        ObjectMapper mapper = jsonMapperBuilder().addMixIn(Map.Entry.class, AsPOJO.class).build();
        _verifyEntry(mapper.readValue(json, Map.Entry.class), "answer", 42);

        // ... or Natural shape
        _verifyEntry(newJsonMapper().readValue("""
                {"answer":42}
                """, Map.Entry.class), "answer", 42);
    }

    @Test
    void typedEntryPreservesValueType() throws Exception {
        Map.Entry<String, Integer> result = MAPPER.readValue(
                """
                {"key":"answer","value":"42"}
                """, new TypeReference<>() { });
        _verifyEntry(result, "answer", Integer.valueOf(42));
    }

    @Test
    void rawEntryPropertyWithFormat() throws Exception {
        PojoFormatHolder result = newJsonMapper().readValue(
                """
                {"entry":{"key":"answer","value":42}}
                """, PojoFormatHolder.class);
        _verifyEntry(result.entry, "answer", 42);

        // Natural format overrides POJO config
        NaturalFormatHolder result2 = MAPPER.readValue(
                """
                {"entry":{"answer":42}}
                """, NaturalFormatHolder.class);
        _verifyEntry(result2.entry, "answer", 42);
    }

    private void _verifyEntry(Map.Entry<?, ?> entry, Object expKey, Object expValue) {
        assertEquals(expKey, entry.getKey());
        assertEquals(expValue, entry.getValue());
    }
}
