package tools.jackson.databind.deser.inject;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.InjectableValues;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.MissingInjectableValueException;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JacksonInject1381Test extends DatabindTestUtil
{
    static class InputDefault
    {
        @JacksonInject(value = "key")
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
        public InputDefaultConstructor(@JacksonInject(value = "key")
                                       @JsonProperty("field") final String field) {
            _field = field;
        }

        public String getField() {
            return _field;
        }
    }

    static class InputTrue
    {
        @JacksonInject(value = "key", useInput = OptBoolean.TRUE)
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
        public InputTrueConstructor(@JacksonInject(value = "key", useInput = OptBoolean.TRUE)
                                    @JsonProperty("field") final String field) {
            _field = field;
        }

        public String getField() {
            return _field;
        }

    }

    static class InputFalse
    {
        @JacksonInject(value = "key", useInput = OptBoolean.FALSE)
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
        public InputFalseConstructor(@JacksonInject(value = "key", useInput = OptBoolean.FALSE)
                                     @JsonProperty("field") final String field) {
            _field = field;
        }

        public String getField() {
            return _field;
        }
    }

    private final String empty = "{}";
    private final String input = "{\"field\": \"input\"}";

    // FAIL_ON_UNKNOWN_INJECT_VALUE enabled (default)
    private final ObjectMapper plainMapper = newJsonMapper();
    private final ObjectMapper injectedMapper = jsonMapperBuilder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_INJECT_VALUE)
            .injectableValues(new InjectableValues.Std().addValue("key", "injected"))
            .build();

    // FAIL_ON_UNKNOWN_INJECT_VALUE disabled
    private final ObjectMapper plainMapperNoFail = jsonMapperBuilder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_INJECT_VALUE)
            .build();
    private final ObjectMapper injectedMapperNoFail = jsonMapperBuilder()
            .injectableValues(new InjectableValues.Std().addValue("key", "injected"))
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_INJECT_VALUE)
            .build();

    @Test
    @DisplayName("input NO, injectable NO, useInput DEFAULT|TRUE|FALSE => exception")
    void test1() {
        assertThrows(MissingInjectableValueException.class,
                () -> plainMapper.readValue(empty, InputDefault.class));
        assertThrows(MissingInjectableValueException.class,
                () -> plainMapper.readValue(empty, InputDefaultConstructor.class));

        assertThrows(MissingInjectableValueException.class,
                () -> plainMapper.readValue(empty, InputTrue.class));
        assertThrows(MissingInjectableValueException.class,
                () -> plainMapper.readValue(empty, InputTrueConstructor.class));

        assertThrows(MissingInjectableValueException.class,
                () -> plainMapper.readValue(empty, InputFalse.class));
        assertThrows(MissingInjectableValueException.class,
                () -> plainMapper.readValue(empty, InputFalseConstructor.class));
    }

    // If we are not to fail on unknown injectable values, no exception either
    @Test
    @DisplayName("FAIL_ON_UNKNOWN_INJECT_VALUE NO, input NO, injectable NO, useInput DEFAULT|TRUE|FALSE => null")
    void test1NoFail() throws Exception {
        assertNull(plainMapperNoFail.readValue(empty, InputDefault.class).getField());
        assertNull(plainMapperNoFail.readValue(empty, InputDefaultConstructor.class).getField());
        assertNull(plainMapperNoFail.readValue(empty, InputTrue.class).getField());
        assertNull(plainMapperNoFail.readValue(empty, InputTrueConstructor.class).getField());
        assertNull(plainMapperNoFail.readValue(empty, InputFalse.class).getField());
        assertNull(plainMapperNoFail.readValue(empty, InputFalseConstructor.class).getField());
    }

    @Test
    @DisplayName("(FAIL_ON_UNKNOWN_INJECT_VALUE YES|NO) input NO, injectable YES, useInput DEFAULT|TRUE|FALSE => injected")
    void test2() throws Exception {
        for (ObjectMapper mapper : new ObjectMapper[] { injectedMapper, injectedMapperNoFail }) {
            assertEquals("injected", mapper.readValue(empty, InputDefault.class).getField());
            assertEquals("injected", mapper.readValue(empty, InputDefaultConstructor.class).getField());
            assertEquals("injected", mapper.readValue(empty, InputTrue.class).getField());
            assertEquals("injected", mapper.readValue(empty, InputTrueConstructor.class).getField());
            assertEquals("injected", mapper.readValue(empty, InputFalse.class).getField());
            assertEquals("injected", mapper.readValue(empty, InputFalseConstructor.class).getField());
        }
    }

    @Test
    @DisplayName("input YES, injectable NO, useInput DEFAULT|FALSE => exception")
    void test3() {
        assertThrows(MissingInjectableValueException.class,
                () -> plainMapper.readValue(input, InputDefault.class));
        assertThrows(MissingInjectableValueException.class,
                () -> plainMapper.readValue(input, InputDefaultConstructor.class));

        assertThrows(MissingInjectableValueException.class,
                () -> plainMapper.readValue(input, InputFalse.class));
        assertThrows(MissingInjectableValueException.class,
                () -> plainMapper.readValue(input, InputFalseConstructor.class));
    }

    @Test
    @DisplayName("FAIL_ON_UNKNOWN_INJECT_VALUE NO, input YES, injectable NO, useInput DEFAULT|FALSE => [varied]")
    void test3NoFail() throws Exception {
        assertEquals("input", plainMapperNoFail.readValue(input, InputDefault.class).getField());
        assertEquals("input", plainMapperNoFail.readValue(input, InputDefaultConstructor.class).getField());
        assertNull(plainMapperNoFail.readValue(input, InputFalse.class).getField());
        assertNull(plainMapperNoFail.readValue(input, InputFalseConstructor.class).getField());
    }

    @Test
    @DisplayName("(FAIL_ON_UNKNOWN_INJECT_VALUE YES|NO) input YES, injectable NO, useInput TRUE => input")
    void test4() throws Exception {
        for (ObjectMapper mapper : new ObjectMapper[] { plainMapper, plainMapperNoFail }) {
            assertEquals("input", mapper.readValue(input, InputTrue.class).getField());
            assertEquals("input", mapper.readValue(input, InputTrueConstructor.class).getField());
        }
    }

    @Test
    @DisplayName("(FAIL_ON_UNKNOWN_INJECT_VALUE YES|NO) input YES, injectable YES, useInput DEFAULT|FALSE => injected")
    void test5() throws Exception {
        for (ObjectMapper mapper : new ObjectMapper[] { injectedMapper, injectedMapperNoFail }) {
            assertEquals("injected", mapper.readValue(input, InputDefault.class).getField());
            assertEquals("injected", mapper.readValue(input, InputDefaultConstructor.class).getField());
            assertEquals("injected", mapper.readValue(input, InputFalse.class).getField());
            assertEquals("injected", mapper.readValue(input, InputFalseConstructor.class).getField());
        }
    }

    @Test
    @DisplayName("(FAIL_ON_UNKNOWN_INJECT_VALUE YES|NO) input YES, injectable YES, useInput TRUE => input")
    void test6() throws Exception {
        for (ObjectMapper mapper : new ObjectMapper[] { injectedMapper, injectedMapperNoFail }) {
            assertEquals("input", mapper.readValue(input, InputTrue.class).getField());
            assertEquals("input", mapper.readValue(input, InputTrueConstructor.class).getField());
        }
    }
}
