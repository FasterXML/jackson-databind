package tools.jackson.databind.deser.inject;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JacksonInject;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.InjectableValues;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.exc.InvalidDefinitionException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static tools.jackson.databind.testutil.DatabindTestUtil.*;

public class InvalidInjectionTest
{
    static class OverloadedSetters {
        @JacksonInject("v") public void setValue(String v) { }
        @JacksonInject("v") public void setValue(Object v) { }
    }

    static class RenamedSetters {
        @JsonProperty("value") @JacksonInject("v") public void setFirst(String v) { }
        @JsonProperty("value") @JacksonInject("v") public void setSecond(Object v) { }
    }

    /*
    /**********************************************************
    /* Unit tests
    /**********************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void duplicateSettersForSameProperty()
    {
        for (Class<?> type : List.of(OverloadedSetters.class, RenamedSetters.class)) {
            ObjectReader reader = MAPPER.readerFor(type)
                    .with(new InjectableValues.Std().addValue("v", "injected"));
            InvalidDefinitionException e = assertThrows(InvalidDefinitionException.class,
                    () -> reader.readValue("{}"), type.getName());
            verifyException(e, "Duplicate injectable value");
        }
    }
}
