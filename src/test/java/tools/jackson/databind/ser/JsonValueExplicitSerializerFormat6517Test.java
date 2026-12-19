package tools.jackson.databind.ser;

import java.util.Collections;
import java.util.Date;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonValue;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.BeanProperty;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.jdk.JavaUtilDateSerializer;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

// [databind#6517]: `@JsonFormat` on `@JsonValue` accessor must be honored
// also when accessor has explicit serializer (`@JsonSerialize(using=...)`)
class JsonValueExplicitSerializerFormat6517Test extends DatabindTestUtil
{
    static class FieldValue {
        @JsonValue
        @JsonSerialize(using = JavaUtilDateSerializer.class)
        @JsonFormat(pattern = "yyyy-MM", timezone = "UTC")
        public Date value = new Date(0L);
    }

    static class MethodValue {
        @JsonValue
        @JsonSerialize(using = JavaUtilDateSerializer.class)
        @JsonFormat(pattern = "yyyy-MM", timezone = "UTC")
        public Date value() {
            return new Date(0L);
        }
    }

    static class Wrapper {
        public FieldValue value = new FieldValue();
    }

    // [databind#2822]: format of enclosing property has precedence
    static class WrapperWithFormat {
        @JsonFormat(pattern = "yyyy", timezone = "UTC")
        public FieldValue value = new FieldValue();
    }

    // Contextual key serializer: prefixes key with type of property it gets
    // contextualized with, if any
    static class PrefixingDateKeySerializer extends ValueSerializer<Date> {
        private final String _prefix;

        PrefixingDateKeySerializer(String prefix) {
            _prefix = prefix;
        }

        @Override
        public ValueSerializer<?> createContextual(SerializationContext ctxt, BeanProperty prop) {
            return new PrefixingDateKeySerializer((prop == null) ? ""
                    : prop.getType().getRawClass().getSimpleName() + ":");
        }

        @Override
        public void serialize(Date value, JsonGenerator g, SerializationContext ctxt) {
            g.writeName(_prefix + value.getTime());
        }
    }

    static class Key {
        @JsonValue
        public Date value() {
            return new Date(0L);
        }
    }

    static class MapWrapper {
        public Map<Key, String> map = Collections.singletonMap(new Key(), "x");
    }

    // Custom contextual serializer: reports property it gets contextualized with
    static class PropertyReportingSerializer extends ValueSerializer<String> {
        private final String _propDesc;

        public PropertyReportingSerializer() {
            this("none");
        }

        PropertyReportingSerializer(String propDesc) {
            _propDesc = propDesc;
        }

        @Override
        public ValueSerializer<?> createContextual(SerializationContext ctxt, BeanProperty prop) {
            return new PropertyReportingSerializer((prop == null) ? "null"
                    : prop.getName() + ":" + prop.getType().getRawClass().getSimpleName());
        }

        @Override
        public void serialize(String value, JsonGenerator g, SerializationContext ctxt) {
            g.writeString(_propDesc + "/" + value);
        }
    }

    static class ContextualValue {
        @JsonValue
        @JsonSerialize(using = PropertyReportingSerializer.class)
        public String value = "x";
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    void fieldFormatWithExplicitSerializer() {
        assertEquals(q("1970-01"), MAPPER.writeValueAsString(new FieldValue()));
    }

    @Test
    void methodFormatWithExplicitSerializer() {
        assertEquals(q("1970-01"), MAPPER.writeValueAsString(new MethodValue()));
    }

    @Test
    void nestedFormatWithExplicitSerializer() {
        assertEquals("""
                {"value":"1970-01"}""",
                MAPPER.writeValueAsString(new Wrapper()));
    }

    @Test
    void enclosingFormatTakesPrecedence() {
        assertEquals("""
                {"value":"1970"}""",
                MAPPER.writeValueAsString(new WrapperWithFormat()));
    }

    // [databind#6517]: explicit serializer at root level is now contextualized with
    // property backed by the `@JsonValue` accessor, instead of `null`
    @Test
    void customContextualSerializerAtRoot() {
        assertEquals(q("value:String/x"), MAPPER.writeValueAsString(new ContextualValue()));
    }

    // Key serializer for `@JsonValue` key type is passed as explicit delegate,
    // but must still be contextualized with the enclosing (`Map`) property, if any
    @Test
    void mapKeyDelegateContextualization() {
        ObjectMapper mapper = JsonMapper.builder()
                .addModule(new SimpleModule()
                        .addKeySerializer(Date.class, new PrefixingDateKeySerializer("")))
                .build();
        assertEquals("""
                {"map":{"Map:0":"x"}}""",
                mapper.writeValueAsString(new MapWrapper()));
        assertEquals("""
                {"0":"x"}""",
                mapper.writeValueAsString(new MapWrapper().map));
    }
}
