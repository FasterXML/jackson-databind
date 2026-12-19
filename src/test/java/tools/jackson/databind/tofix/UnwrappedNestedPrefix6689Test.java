package tools.jackson.databind.tofix;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.testutil.failure.JacksonTestFailureExpected;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Follow-up to [databind#6689]: enclosing bean does not know that a value unwrapped
// within its own unwrapped value has an any-setter: so properties for it are dropped;
// or if the value in between has no properties of its own, everything is passed to it.
class UnwrappedNestedPrefix6689Test extends DatabindTestUtil
{
    static class AnyBean {
        @JsonAnySetter
        public Map<String, Object> extra = new LinkedHashMap<>();
    }

    static class Mid {
        public String mid;

        @JsonUnwrapped(prefix = "b-")
        public AnyBean inner;
    }

    static class Outer {
        @JsonUnwrapped(prefix = "a-")
        public Mid mid;
    }

    static class MidWithoutProperties {
        @JsonUnwrapped(prefix = "b-")
        public AnyBean inner;
    }

    static class OuterWithAnySetter {
        @JsonUnwrapped(prefix = "a-")
        public MidWithoutProperties mid;

        @JsonAnySetter
        public Map<String, Object> outerExtra = new LinkedHashMap<>();
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    @JacksonTestFailureExpected
    @Test
    void nestedPrefixesChainOnDeserialization() throws Exception
    {
        Outer result = MAPPER.readValue("""
                {"a-mid":"m","a-b-age":64}""", Outer.class);
        assertEquals(Map.of("age", 64), result.mid.inner.extra);
    }

    @JacksonTestFailureExpected
    @Test
    void nonMatchingNameFallsBackToOuterAnySetter() throws Exception
    {
        OuterWithAnySetter result = MAPPER.readValue("""
                {"a-b-age":64,"zz":3}""", OuterWithAnySetter.class);
        assertEquals(Map.of("age", 64), result.mid.inner.extra);
        assertEquals(Map.of("zz", 3), result.outerExtra);
    }
}
