package tools.jackson.databind.ser;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.util.StdConverter;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JsonValueScalarTypeId6691Test extends DatabindTestUtil
{
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    interface Base { }

    @JsonTypeName("direct")
    record Direct(@JsonValue String value) implements Base { }

    @JsonTypeName("optional")
    record OptionalValue(@JsonValue Optional<String> value) implements Base { }

    @JsonTypeName("reference")
    record Reference(@JsonValue AtomicReference<Integer> value) implements Base { }

    @JsonTypeName("converted")
    record Converted(@JsonValue Value value) implements Base { }

    @JsonTypeName("double")
    record DoubleValue(@JsonValue Optional<Double> value) implements Base { }

    @JsonSerialize(converter = ToBoolean.class)
    static class Value { }

    static class ToBoolean extends StdConverter<Value, Boolean> {
        @Override
        public Boolean convert(Value value) {
            return true;
        }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    void directStringKeepsTypeId() {
        assertEquals("[\"direct\",\"x\"]", MAPPER.writeValueAsString(new Direct("x")));
    }

    @Test
    void optionalStringKeepsTypeId() {
        assertEquals("[\"optional\",\"x\"]",
                MAPPER.writeValueAsString(new OptionalValue(Optional.of("x"))));
    }

    @Test
    void referenceIntegerKeepsTypeId() {
        assertEquals("[\"reference\",42]",
                MAPPER.writeValueAsString(new Reference(new AtomicReference<>(42))));
    }

    @Test
    void convertedBooleanKeepsTypeId() {
        assertEquals("[\"converted\",true]", MAPPER.writeValueAsString(new Converted(new Value())));
    }

    @Test
    void optionalDoubleKeepsTypeId() {
        assertEquals("[\"double\",1.5]",
                MAPPER.writeValueAsString(new DoubleValue(Optional.of(1.5))));
    }
}
