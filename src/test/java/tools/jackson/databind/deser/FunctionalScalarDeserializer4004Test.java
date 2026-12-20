package tools.jackson.databind.deser;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import tools.jackson.core.JsonParser;
import tools.jackson.core.type.TypeReference;

import tools.jackson.databind.DatabindException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.deser.std.FunctionalScalarDeserializer;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.type.LogicalType;

import static org.junit.jupiter.api.Assertions.*;
import static tools.jackson.databind.testutil.DatabindTestUtil.*;

// [databind#4004]: Add FunctionalScalarDeserializer for functional-style deserialization
public class FunctionalScalarDeserializer4004Test
{
    // Simple value type for testing
    static class Bar {
        private final String value;

        private Bar(String value) {
            this.value = value;
        }

        public static Bar of(String value) {
            return new Bar(value);
        }

        public String getValue() {
            return value;
        }
    }

    // Wrapper POJO for testing deserialization as a field
    static class BarWrapper {
        public Bar bar;
    }

    // Mapper with simple {@code Bar::of} deserializer
    private final ObjectMapper MAPPER = _mapper(
            new FunctionalScalarDeserializer<>(Bar.class, Bar::of));

    /*
    /**********************************************************************
    /* Test methods, construction
    /**********************************************************************
     */

    @Test
    public void testClassOrJavaTypeWithFunction() throws Exception
    {
        assertEquals("hello", MAPPER.readValue("\"hello\"", Bar.class).getValue());

        JavaType barType = MAPPER.constructType(Bar.class);
        ObjectMapper mapper = _mapper(new FunctionalScalarDeserializer<>(barType, Bar::of));
        assertEquals("javatype", mapper.readValue("\"javatype\"", Bar.class).getValue());
    }

    @Test
    public void testClassOrJavaTypeWithBiFunction() throws Exception
    {
        ObjectMapper mapper = _mapper(new FunctionalScalarDeserializer<>(Bar.class,
                (p, ctx) -> Bar.of("prefix:" + p.getValueAsString())));
        assertEquals("prefix:test", mapper.readValue("\"test\"", Bar.class).getValue());

        JavaType barType = MAPPER.constructType(Bar.class);
        mapper = _mapper(new FunctionalScalarDeserializer<>(barType,
                (p, ctx) -> Bar.of("bi:" + p.getValueAsString())));
        assertEquals("bi:test", mapper.readValue("\"test\"", Bar.class).getValue());
    }

    /*
    /**********************************************************************
    /* Test methods, input shapes
    /**********************************************************************
     */

    @Test
    public void testFromScalars() throws Exception
    {
        // Numbers and Booleans are coerced into text
        for (String json : new String[] { "123", "3.14159", "-42", "true", "false" }) {
            assertEquals(json, MAPPER.readValue(json, Bar.class).getValue());
        }
        assertNull(MAPPER.readValue("null", Bar.class));
        // By default, empty string returns null for OtherScalar type
        assertNull(MAPPER.readValue("\"\"", Bar.class));
    }

    @Test
    public void testEmptyStringCoercion() throws Exception
    {
        ObjectMapper mapper = _mapper(new FunctionalScalarDeserializer<>(Bar.class, Bar::of),
                b -> b.withCoercionConfigDefaults(cfg -> cfg.setCoercion(
                        CoercionInputShape.EmptyString, CoercionAction.Fail)));
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> mapper.readValue("\"\"", Bar.class));
        verifyException(e, "Cannot coerce empty String");

        // AsNull, AsEmpty (which typically returns null for types without defined
        // empty value): both return `null`
        for (CoercionAction act : new CoercionAction[] { CoercionAction.AsNull, CoercionAction.AsEmpty }) {
            ObjectMapper m = _mapper(new FunctionalScalarDeserializer<>(Bar.class, Bar::of),
                    b -> b.withCoercionConfig(LogicalType.OtherScalar, cfg -> cfg.setCoercion(
                            CoercionInputShape.EmptyString, act)));
            assertNull(m.readValue("\"\"", Bar.class));
        }
    }

    @Test
    public void testAsPojoFieldAndInList() throws Exception
    {
        BarWrapper result = MAPPER.readValue("{\"bar\":\"fieldValue\"}", BarWrapper.class);
        assertNotNull(result.bar);
        assertEquals("fieldValue", result.bar.getValue());

        result = MAPPER.readValue("{\"bar\":null}", BarWrapper.class);
        assertNull(result.bar);

        List<Bar> list = MAPPER.readValue("[\"a\", \"b\", \"c\"]",
                new TypeReference<List<Bar>>() {});
        assertEquals(3, list.size());
        assertEquals("a", list.get(0).getValue());
        assertEquals("b", list.get(1).getValue());
        assertEquals("c", list.get(2).getValue());
    }

    @Test
    public void testRejectsJsonArrayAndObject() throws Exception
    {
        for (String json : new String[] { "[\"hello\"]", "{\"value\":\"hello\"}" }) {
            MismatchedInputException e = assertThrows(MismatchedInputException.class,
                    () -> MAPPER.readValue(json, Bar.class));
            verifyException(e, "Cannot deserialize");
        }
    }

    /*
    /**********************************************************************
    /* Test methods, arguments passed to functions
    /**********************************************************************
     */

    @Test
    public void testStringFunctionReceivesText() throws Exception
    {
        final AtomicReference<String> receivedValue = new AtomicReference<>();
        ObjectMapper mapper = _mapper(new FunctionalScalarDeserializer<>(Bar.class, text -> {
                    receivedValue.set(text);
                    return Bar.of(text);
                }));

        // extracted text of String value
        assertEquals("expected-value", mapper.readValue(q("expected-value"), Bar.class).getValue());
        assertEquals("expected-value", receivedValue.get());
        // as well as coerced numeric text
        assertEquals("12345", mapper.readValue("12345", Bar.class).getValue());
        assertEquals("12345", receivedValue.get());
    }

    @Test
    public void testBiFunctionReceivesParserDirectly() throws Exception
    {
        final AtomicReference<String> parserState = new AtomicReference<>();
        ObjectMapper mapper = _mapper(new FunctionalScalarDeserializer<>(Bar.class, (p, ctx) -> {
                    parserState.set(p.currentToken().toString());
                    return Bar.of(p.getValueAsString());
                }));

        Bar result = mapper.readValue("\"test-value\"", Bar.class);

        assertEquals("VALUE_STRING", parserState.get());
        assertEquals("test-value", result.getValue());
    }

    /*
    /**********************************************************************
    /* Test methods, exceptions thrown by functions
    /**********************************************************************
     */

    @Test
    public void testFunctionExceptionsWrapped() throws Exception
    {
        _verifyWrappedFailure(new FunctionalScalarDeserializer<>(Bar.class, s -> {
                    throw new IllegalArgumentException("Invalid format: " + s);
                }), "\"bad\"", "Invalid format");
        _verifyWrappedFailure(new FunctionalScalarDeserializer<>(Bar.class, (p, ctx) -> {
                    throw new IllegalArgumentException("BiFunction error: " + p.getValueAsString());
                }), "\"invalid\"", "BiFunction error");
        _verifyWrappedFailure(new FunctionalScalarDeserializer<>(Bar.class, s -> {
                    throw new RuntimeException("Custom error: " + s);
                }), "\"bad\"", "Custom error");
        _verifyWrappedFailure(new FunctionalScalarDeserializer<>(Bar.class, (p, ctx) -> {
                    throw new RuntimeException("BiFunction custom error: " + p.getValueAsString());
                }), "\"invalid\"", "BiFunction custom error");
    }

    @Test
    public void testJacksonExceptionPropagatedAsIs() throws Exception
    {
        ObjectMapper mapper = _mapper(new FunctionalScalarDeserializer<>(Bar.class, s -> {
                    throw DatabindException.from((JsonParser) null, "User JacksonException");
                }));
        DatabindException e = assertThrows(DatabindException.class,
                () -> mapper.readValue("\"test\"", Bar.class));
        assertEquals("User JacksonException", e.getOriginalMessage());

        ObjectMapper mapper2 = _mapper(new FunctionalScalarDeserializer<>(Bar.class, (p, ctx) -> {
                    throw DatabindException.from(p, "User BiFunction JacksonException");
                }));
        e = assertThrows(DatabindException.class,
                () -> mapper2.readValue("\"test\"", Bar.class));
        assertEquals("User BiFunction JacksonException", e.getOriginalMessage());
    }

    @Test
    public void testWrapExceptionsEnabledOrDisabled() throws Exception
    {
        final FunctionalScalarDeserializer<Bar> deser = new FunctionalScalarDeserializer<>(Bar.class, s -> {
                    throw new RuntimeException("User error");
                });

        // Enabled: should wrap as MismatchedInputException
        ObjectMapper mapper = _mapper(deser,
                b -> b.enable(DeserializationFeature.WRAP_EXCEPTIONS));
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> mapper.readValue("\"test\"", Bar.class));
        verifyException(e, "not a valid textual representation");
        verifyException(e, "User error");

        // Disabled: should not wrap exception
        ObjectMapper mapper2 = _mapper(deser,
                b -> b.disable(DeserializationFeature.WRAP_EXCEPTIONS));
        RuntimeException e2 = assertThrows(RuntimeException.class,
                () -> mapper2.readValue("\"test\"", Bar.class));
        assertFalse(e2 instanceof MismatchedInputException,
                "Should not wrap exception when WRAP_EXCEPTIONS is disabled");
        verifyException(e2, "User error");
    }

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */

    private ObjectMapper _mapper(FunctionalScalarDeserializer<Bar> deser) {
        return _mapper(deser, b -> b);
    }

    private ObjectMapper _mapper(FunctionalScalarDeserializer<Bar> deser,
            UnaryOperator<JsonMapper.Builder> config) {
        return config.apply(jsonMapperBuilder()
                .addModule(new SimpleModule("test").addDeserializer(Bar.class, deser)))
                .build();
    }

    private void _verifyWrappedFailure(FunctionalScalarDeserializer<Bar> deser,
            String json, String expMsg)
    {
        ObjectMapper mapper = _mapper(deser);
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> mapper.readValue(json, Bar.class));
        verifyException(e, "not a valid textual representation");
        verifyException(e, expMsg);
    }
}
