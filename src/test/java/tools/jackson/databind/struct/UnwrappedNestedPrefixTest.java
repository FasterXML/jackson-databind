package tools.jackson.databind.struct;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Serializers of final types are assigned early: outer prefix must still be applied
public class UnwrappedNestedPrefixTest extends DatabindTestUtil
{
    record Name(String first) { }

    record Middle(@JsonUnwrapped(prefix="in_", suffix="_in") Name name) { }

    record Outer(@JsonUnwrapped(prefix="out_", suffix="_out") Middle middle) { }

    record Outermost(@JsonUnwrapped(prefix="top_") Outer outer) { }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    void twoLevelsOfFinalTypes() {
        Outer input = new Outer(new Middle(new Name("Bob")));
        String json = MAPPER.writeValueAsString(input);
        assertEquals(a2q("{'out_in_first_in_out':'Bob'}"), json);
        assertEquals(input, MAPPER.readValue(json, Outer.class));
    }

    @Test
    void threeLevelsOfFinalTypes() {
        Outermost input = new Outermost(new Outer(new Middle(new Name("Bob"))));
        String json = MAPPER.writeValueAsString(input);
        assertEquals(a2q("{'top_out_in_first_in_out':'Bob'}"), json);
        assertEquals(input, MAPPER.readValue(json, Outermost.class));
    }

    // and using a type on its own must not pick up prefixes of enclosing ones
    @Test
    void innerTypeUnaffectedByEnclosingOne() {
        MAPPER.writeValueAsString(new Outer(new Middle(new Name("Bob"))));
        assertEquals(a2q("{'in_first_in':'Bob'}"),
                MAPPER.writeValueAsString(new Middle(new Name("Bob"))));
    }
}
