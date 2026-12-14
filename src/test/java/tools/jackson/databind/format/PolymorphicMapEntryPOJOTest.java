package tools.jackson.databind.format;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

class PolymorphicMapEntryPOJOTest extends DatabindTestUtil
{
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes(@JsonSubTypes.Type(value = Key.class, name = "key"))
    static abstract class KeyBase {
        public String label;
    }

    static class Key extends KeyBase { }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes(@JsonSubTypes.Type(value = Value.class, name = "value"))
    static abstract class ValueBase {
        public int number;
    }

    static class Value extends ValueBase { }

    static class Holder {
        @JsonFormat(shape = JsonFormat.Shape.POJO)
        public Map.Entry<KeyBase, ValueBase> entry;
    }

    private final ObjectMapper MAPPER = jsonMapperBuilder()
            .withConfigOverride(Map.Entry.class,
                    o -> o.setFormat(JsonFormat.Value.forShape(JsonFormat.Shape.POJO)))
            .build();

    @Test
    void polymorphicKeyAndOrValue() throws Exception {
        Map.Entry<KeyBase, ValueBase> result = MAPPER.readValue(
                """
                {"key":{"kind":"key","label":"answer"},"value":{"kind":"value","number":42}}
                """, new TypeReference<>() { });
        _verifyKey(result.getKey());
        _verifyValue(result.getValue());

        Map.Entry<KeyBase, String> keyOnly = MAPPER.readValue(
                """
                {"key":{"kind":"key","label":"answer"},"value":"plain"}
                """,
                new TypeReference<>() { });
        _verifyKey(keyOnly.getKey());
        assertEquals("plain", keyOnly.getValue());

        Map.Entry<String, ValueBase> valueOnly = MAPPER.readValue(
                """
                {"key":"plain","value":{"kind":"value","number":42}}
                """,
                new TypeReference<>() { });
        assertEquals("plain", valueOnly.getKey());
        _verifyValue(valueOnly.getValue());
    }

    @Test
    void propertyLevelPOJOShape() throws Exception {
        Holder result = newJsonMapper().readValue(
                """
                {"entry":{"key":{"kind":"key","label":"answer"},"value":{"kind":"value","number":42}}}
                """, Holder.class);
        _verifyKey(result.entry.getKey());
        _verifyValue(result.entry.getValue());
    }

    @Test
    void naturalShapeStillSupportsPolymorphicValues() throws Exception {
        Map.Entry<String, ValueBase> result = newJsonMapper().readValue(
                """
                {"answer":{"kind":"value","number":42}}
                """, new TypeReference<>() { });
        assertEquals("answer", result.getKey());
        _verifyValue(result.getValue());
    }

    private void _verifyKey(KeyBase key) {
        assertInstanceOf(Key.class, key);
        assertEquals("answer", key.label);
    }

    private void _verifyValue(ValueBase value) {
        assertInstanceOf(Value.class, value);
        assertEquals(42, value.number);
    }
}
