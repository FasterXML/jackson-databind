package tools.jackson.databind.ser;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonIncludeProperties;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.annotation.JsonValue;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

// [databind#6519]: `@JsonValue` value serializer must still see enclosing property
// (like its `@JsonSerialize(contentUsing)`), regression from [databind#4762]
class JsonValueEnclosingProperty6519Test extends DatabindTestUtil
{
    static class UpperSerializer extends ValueSerializer<Object> {
        @Override
        public void serialize(Object value, JsonGenerator g, SerializationContext ctxt) {
            g.writeString(value.toString().toUpperCase());
        }
    }

    // Non-final value type: value serializer resolved dynamically
    static class ListHolder {
        @JsonValue
        public List<String> values() { return Arrays.asList("a", "b"); }
    }

    // Final value type: value serializer resolved statically
    static class ArrayHolder {
        @JsonValue
        public String[] values() { return new String[] { "a", "b" }; }
    }

    static class ListWrapper {
        @JsonSerialize(contentUsing = UpperSerializer.class)
        public ListHolder holder = new ListHolder();
    }

    static class ArrayWrapper {
        @JsonSerialize(contentUsing = UpperSerializer.class)
        public ArrayHolder holder = new ArrayHolder();
    }

    static class LowerSerializer extends ValueSerializer<Object> {
        @Override
        public void serialize(Object value, JsonGenerator g, SerializationContext ctxt) {
            g.writeString(value.toString().toLowerCase());
        }
    }

    // `contentUsing` on accessor
    static class ListHolderWithContentSer {
        @JsonValue
        @JsonSerialize(contentUsing = UpperSerializer.class)
        public List<String> values() { return Arrays.asList("a", "B"); }
    }

    // Unrelated `@JsonSerialize` setting on enclosing property must not hide
    // `contentUsing` of the accessor
    static class TypingWrapper {
        @JsonSerialize(typing = JsonSerialize.Typing.STATIC)
        public ListHolderWithContentSer holder = new ListHolderWithContentSer();
    }

    // But same setting on enclosing property has precedence
    static class ContentSerWrapper {
        @JsonSerialize(contentUsing = LowerSerializer.class)
        public ListHolderWithContentSer holder = new ListHolderWithContentSer();
    }

    // [databind#6418]: name filters on enclosing property

    @JsonPropertyOrder({ "keep", "drop" })
    record Payload(int keep, int drop) { }

    static class UntypedPayloadHolder {
        @JsonValue
        public Object value() { return new Payload(1, 2); }
    }

    static class TypedPayloadHolder {
        @JsonValue
        public Payload value() { return new Payload(1, 2); }
    }

    static class MapHolder {
        @JsonValue
        public Map<String, Integer> value() {
            Map<String, Integer> map = new LinkedHashMap<>();
            map.put("keep", 1);
            map.put("drop", 2);
            return map;
        }
    }

    @JsonPropertyOrder({ "untyped", "typed", "map" })
    static class IgnoreWrapper {
        @JsonIgnoreProperties("drop")
        public UntypedPayloadHolder untyped = new UntypedPayloadHolder();

        @JsonIgnoreProperties("drop")
        public TypedPayloadHolder typed = new TypedPayloadHolder();

        @JsonIgnoreProperties("drop")
        public MapHolder map = new MapHolder();
    }

    @JsonPropertyOrder({ "untyped", "typed", "map" })
    static class IncludeWrapper {
        @JsonIncludeProperties("keep")
        public UntypedPayloadHolder untyped = new UntypedPayloadHolder();

        @JsonIncludeProperties("keep")
        public TypedPayloadHolder typed = new TypedPayloadHolder();

        @JsonIncludeProperties("keep")
        public MapHolder map = new MapHolder();
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    void enclosingContentSerializerDynamic() {
        assertEquals("""
                {"holder":["A","B"]}""",
                MAPPER.writeValueAsString(new ListWrapper()));
    }

    @Test
    void enclosingContentSerializerStatic() {
        assertEquals("""
                {"holder":["A","B"]}""",
                MAPPER.writeValueAsString(new ArrayWrapper()));
    }

    @Test
    void accessorContentSerializerWithEnclosingSerializeAnnotation() {
        assertEquals("""
                {"holder":["A","B"]}""",
                MAPPER.writeValueAsString(new TypingWrapper()));
    }

    @Test
    void enclosingContentSerializerOverridesAccessor() {
        assertEquals("""
                {"holder":["a","b"]}""",
                MAPPER.writeValueAsString(new ContentSerWrapper()));
    }

    // [databind#6418]
    @Test
    void enclosingIgnoreProperties() {
        assertEquals("""
                {"untyped":{"keep":1},"typed":{"keep":1},"map":{"keep":1}}""",
                MAPPER.writeValueAsString(new IgnoreWrapper()));
    }

    // [databind#6418]
    @Test
    void enclosingIncludeProperties() {
        assertEquals("""
                {"untyped":{"keep":1},"typed":{"keep":1},"map":{"keep":1}}""",
                MAPPER.writeValueAsString(new IncludeWrapper()));
    }
}
