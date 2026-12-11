package tools.jackson.databind.deser.inject;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.InjectableValues;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class JacksonInject1381WithOptionalTest extends DatabindTestUtil
{
    static class InputDefault
    {
        @JacksonInject(value = "key", optional = OptBoolean.TRUE)
        @JsonProperty("field")
        private final String _field;

        @JsonCreator
        public InputDefault(@JsonProperty("field") final String field) {
            _field = field;
        }

        public String getField() {
            return _field;
        }
    }

    static class InputDefaultConstructor
    {
        private final String _field;

        @JsonCreator
        public InputDefaultConstructor(@JacksonInject(value = "key", optional = OptBoolean.TRUE)
                            @JsonProperty("field") final String field) {
            _field = field;
        }

        public String getField() {
            return _field;
        }
    }

    static class InputTrue
    {
        @JacksonInject(value = "key", useInput = OptBoolean.TRUE, optional = OptBoolean.TRUE)
        @JsonProperty("field")
        private final String _field;

        @JsonCreator
        public InputTrue(@JsonProperty("field") final String field) {
            _field = field;
        }

        public String getField() {
            return _field;
        }
    }

    static class InputTrueConstructor
    {
        private final String _field;

        @JsonCreator
        public InputTrueConstructor(@JacksonInject(value = "key", useInput = OptBoolean.TRUE, optional = OptBoolean.TRUE)
                         @JsonProperty("field") final String field) {
            _field = field;
        }

        public String getField() {
            return _field;
        }

    }

    static class InputFalse
    {
        @JacksonInject(value = "key", useInput = OptBoolean.FALSE, optional = OptBoolean.TRUE)
        @JsonProperty("field")
        private final String _field;

        @JsonCreator
        public InputFalse(@JsonProperty("field") final String field) {
            _field = field;
        }

        public String getField() {
            return _field;
        }
    }

    static class InputFalseConstructor
    {
        private final String _field;

        @JsonCreator
        public InputFalseConstructor(@JacksonInject(value = "key", useInput = OptBoolean.FALSE, optional = OptBoolean.TRUE)
                          @JsonProperty("field") final String field) {
            _field = field;
        }

        public String getField() {
            return _field;
        }
    }

    private final String empty = "{}";
    private final String input = "{\"field\": \"input\"}";

    // With optional = YES, FAIL_ON_UNKNOWN_INJECT_VALUE should not matter:
    // test with both default (enabled) and disabled
    private final ObjectMapper[] PLAIN_MAPPERS = new ObjectMapper[] {
            newJsonMapper(),
            jsonMapperBuilder()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_INJECT_VALUE)
                .build()
    };
    private final ObjectMapper[] INJECTED_MAPPERS = new ObjectMapper[] {
            jsonMapperBuilder()
                .injectableValues(new InjectableValues.Std().addValue("key", "injected"))
                .build(),
            jsonMapperBuilder()
                .injectableValues(new InjectableValues.Std().addValue("key", "injected"))
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_INJECT_VALUE)
                .build()
    };

    // Optional=true so should NOT throw exceptions
    @Test
    @DisplayName("optional YES, input NO, injectable NO, useInput DEFAULT|TRUE|FALSE => null")
    void test1() throws Exception {
        for (ObjectMapper plainMapper : PLAIN_MAPPERS) {
            assertNull(plainMapper.readValue(empty, InputDefault.class).getField());
            assertNull(plainMapper.readValue(empty, InputDefaultConstructor.class).getField());
            assertNull(plainMapper.readValue(empty, InputTrue.class).getField());
            assertNull(plainMapper.readValue(empty, InputTrueConstructor.class).getField());
            assertNull(plainMapper.readValue(empty, InputFalse.class).getField());
            assertNull(plainMapper.readValue(empty, InputFalseConstructor.class).getField());
        }
    }

    @Test
    @DisplayName("optional YES, input NO, injectable YES, useInput DEFAULT|TRUE|FALSE => injected")
    void test2() throws Exception {
        for (ObjectMapper injectedMapper : INJECTED_MAPPERS) {
            assertEquals("injected", injectedMapper.readValue(empty, InputDefault.class).getField());
            assertEquals("injected", injectedMapper.readValue(empty, InputDefaultConstructor.class).getField());
            assertEquals("injected", injectedMapper.readValue(empty, InputTrue.class).getField());
            assertEquals("injected", injectedMapper.readValue(empty, InputTrueConstructor.class).getField());
            assertEquals("injected", injectedMapper.readValue(empty, InputFalse.class).getField());
            assertEquals("injected", injectedMapper.readValue(empty, InputFalseConstructor.class).getField());
        }
    }

    @Test
    @DisplayName("optional YES, input YES, injectable NO, useInput DEFAULT|TRUE|FALSE => [varied]")
    void test3() throws Exception {
        for (ObjectMapper plainMapper : PLAIN_MAPPERS) {
            assertEquals("input", plainMapper.readValue(input, InputDefault.class).getField());
            assertEquals("input", plainMapper.readValue(input, InputDefaultConstructor.class).getField());
            assertNull(plainMapper.readValue(input, InputFalse.class).getField());
            assertNull(plainMapper.readValue(input, InputFalseConstructor.class).getField());
            assertEquals("input", plainMapper.readValue(input, InputTrue.class).getField());
            assertEquals("input", plainMapper.readValue(input, InputTrueConstructor.class).getField());
        }
    }

    @Test
    @DisplayName("optional YES, input YES, injectable YES, useInput DEFAULT|FALSE => injected")
    void test4() throws Exception {
        for (ObjectMapper injectedMapper : INJECTED_MAPPERS) {
            assertEquals("injected", injectedMapper.readValue(input, InputDefault.class).getField());
            assertEquals("injected", injectedMapper.readValue(input, InputDefaultConstructor.class).getField());
            assertEquals("injected", injectedMapper.readValue(input, InputFalse.class).getField());
            assertEquals("injected", injectedMapper.readValue(input, InputFalseConstructor.class).getField());
        }
    }

    @Test
    @DisplayName("optional YES, input YES, injectable YES, useInput TRUE => input")
    void test5() throws Exception {
        for (ObjectMapper injectedMapper : INJECTED_MAPPERS) {
            assertEquals("input", injectedMapper.readValue(input, InputTrue.class).getField());
            assertEquals("input", injectedMapper.readValue(input, InputTrueConstructor.class).getField());
        }
    }
}
