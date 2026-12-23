package tools.jackson.databind.struct;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class UnwrappedPropertyIgnoral6505Test {
    static class Value {
        public String a;
    }

    static class Child {
        public int id;
        @JsonUnwrapped
        public Value value;
    }

    static class Holder {
        @JsonIgnoreProperties("value")
        public Child child;
        public Child sibling;
    }

    record Pair(@JsonUnwrapped Value value, @JsonUnwrapped(prefix = "other_") Value other) { }

    static class PairHolder {
        @JsonIgnoreProperties("value")
        public Pair child;
    }

    @Test
    void ignoreUnwrappedPropertyOnlyOnAnnotatedChild() throws Exception {
        Holder result = JsonMapper.builder().build().readValue(
                """
                {"child":{"id":2,"a":"x"},"sibling":{"a":"y"}}
                """, Holder.class);
        assertEquals(2, result.child.id);
        assertEquals("y", result.sibling.value.a);
        assertNull(result.child.value);
    }

    @Test
    void ignoreOneOfTwoUnwrappedCreatorProperties() throws Exception {
        PairHolder result = JsonMapper.builder().build().readValue(
                """
                {"child":{"a":"x","other_a":"y"}}
                """, PairHolder.class);
        assertEquals("y", result.child.other().a);
        assertNull(result.child.value());
    }

    @Test
    void retainedUnwrappedPropertyStillMatchesCaseInsensitively() throws Exception {
        PairHolder result = JsonMapper.builder()
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build().readValue("""
                {"child":{"A":"x","OTHER_A":"y"}}
                """, PairHolder.class);
        assertNull(result.child.value());
        assertEquals("y", result.child.other().a);
    }

    // Flattened names of an ignored unwrapped property are skipped, not unknown
    @Test
    void ignoredUnwrappedNamesNotUnknown() throws Exception {
        ObjectMapper mapper = JsonMapper.builder()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
        Holder result = mapper.readValue("""
                {"child":{"id":2,"a":"x"},"sibling":{"a":"y"}}
                """, Holder.class);
        assertEquals(2, result.child.id);
        assertNull(result.child.value);
        assertEquals("y", result.sibling.value.a);

        PairHolder pair = mapper.readValue("""
                {"child":{"a":"x","other_a":"y"}}
                """, PairHolder.class);
        assertNull(pair.child.value());
        assertEquals("y", pair.child.other().a);
    }
}
