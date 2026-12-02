package tools.jackson.databind.ser;

import java.util.Collections;
import java.util.Date;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonValue;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.annotation.JsonSerialize;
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

    // Key serializers for `@JsonValue` key types go through the same code path
    static class Key {
        @JsonValue
        @JsonFormat(pattern = "yyyy-MM", timezone = "UTC")
        public Date value = new Date(0L);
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

    // Key serializer for `@JsonValue` key type is passed as explicit delegate, so
    // it is contextualized the same way; but `Date` key serializer does not use
    // `@JsonFormat` so output is unchanged by [databind#6517]
    @Test
    void mapKeyWithJsonValue() {
        Map<Key, String> map = Collections.singletonMap(new Key(), "x");
        assertEquals("""
                {"1970-01-01T00:00:00.000Z":"x"}""",
                MAPPER.writeValueAsString(map));
    }
}
