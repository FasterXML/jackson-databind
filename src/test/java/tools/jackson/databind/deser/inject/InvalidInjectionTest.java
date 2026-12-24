package tools.jackson.databind.deser.inject;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JacksonInject;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.InjectableValues;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.exc.InvalidDefinitionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static tools.jackson.databind.testutil.DatabindTestUtil.*;

public class InvalidInjectionTest
{
    static class Bean1 {
        @JacksonInject protected String prop1;
        @JacksonInject protected String prop2;
    }

    static class Bean2 {
        @JacksonInject("x") protected String prop1;
        @JacksonInject("x") protected String prop2;
    }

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
    public void testDuplicateSettersForSameProperty()
    {
        for (Class<?> type : new Class<?>[] { OverloadedSetters.class, RenamedSetters.class }) {
            ObjectReader reader = MAPPER.readerFor(type)
                    .with(new InjectableValues.Std().addValue("v", "injected"));
            InvalidDefinitionException e = assertThrows(InvalidDefinitionException.class,
                    () -> reader.readValue("{}"), type.getName());
            verifyException(e, "Duplicate injectable value");
        }
    }

    @Test
    public void testSharedFieldIds()
    {
        Bean1 implicit = MAPPER.readerFor(Bean1.class)
                .with(new InjectableValues.Std().addValue(String.class, "implicit")).readValue("{}");
        assertEquals("implicit", implicit.prop1);
        assertEquals("implicit", implicit.prop2);

        Bean2 explicit = MAPPER.readerFor(Bean2.class)
                .with(new InjectableValues.Std().addValue("x", "explicit")).readValue("{}");
        assertEquals("explicit", explicit.prop1);
        assertEquals("explicit", explicit.prop2);
    }
}
