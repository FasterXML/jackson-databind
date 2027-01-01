package tools.jackson.databind.jsontype.deduct;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// Deduction must use the names that `@JsonUnwrapped` properties are written with
public class DeductionWithUnwrappedTest extends DatabindTestUtil
{
    record Name(String first, String last) { }

    record Wrapper(@JsonUnwrapped(prefix="in_") Name name) { }

    @JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION)
    @JsonSubTypes({ @JsonSubTypes.Type(Person.class), @JsonSubTypes.Type(Nested.class),
        @JsonSubTypes.Type(Other.class), @JsonSubTypes.Type(Generic.class) })
    interface Base { }

    record Person(@JsonUnwrapped Name name) implements Base { }

    record Nested(@JsonUnwrapped(prefix="out_") Wrapper wrapper) implements Base { }

    record Other(int code) implements Base { }

    record Box<T>(@JsonUnwrapped T value) { }

    record Label(String text) { }

    record Generic(@JsonUnwrapped Box<Box<Label>> box) implements Base { }

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    void unwrappedRoundTrip() {
        Base input = new Person(new Name("Bob", "Smith"));
        String json = MAPPER.writeValueAsString(input);
        assertEquals(a2q("{'first':'Bob','last':'Smith'}"), json);
        assertEquals(input, MAPPER.readValue(json, Base.class));
    }

    @Test
    void nestedUnwrappedWithPrefixes() {
        assertEquals(new Nested(new Wrapper(new Name("Bob", "Smith"))),
                MAPPER.readValue(a2q("{'out_in_first':'Bob','out_in_last':'Smith'}"), Base.class));
    }

    // same raw class twice, but not a cycle
    @Test
    void nestedGenericWrappers() {
        assertEquals(new Generic(new Box<>(new Box<>(new Label("x")))),
                MAPPER.readValue(a2q("{'text':'x'}"), Base.class));
    }

    @Test
    void otherSubtypeStillDeduced() {
        assertEquals(new Other(3), MAPPER.readValue(a2q("{'code':3}"), Base.class));
    }
}
