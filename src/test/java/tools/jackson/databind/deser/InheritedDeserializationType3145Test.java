package tools.jackson.databind.deser;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonDeserializeAs;

import tools.jackson.databind.DatabindException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.annotation.JsonDeserialize;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.testutil.DatabindTestUtil.*;

class InheritedDeserializationType3145Test
{
    @JsonDeserialize(as = DefaultShape.class)
    interface Shape { }

    @JsonDeserializeAs(DefaultShape.class)
    interface OtherShape { }

    record DefaultShape(int size) implements Shape, OtherShape { }
    record ExplicitShape(int size) implements Shape { }
    record ExplicitOtherShape(int size) implements OtherShape { }

    @JsonDeserializeAs(SelectedShape.class)
    interface Selected extends Shape { }

    record SelectedShape(int size) implements Selected { }

    @JsonDeserialize(as = String.class)
    interface InvalidShape { }

    record InvalidImplementation(int size) implements InvalidShape { }

    private static final String JSON = """
            {"size":42}
            """;

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    void explicitImplementationOverridesInheritedDefault() {
        assertEquals(new DefaultShape(42), MAPPER.readValue(JSON, Shape.class));
        assertEquals(new ExplicitShape(42), MAPPER.readerFor(ExplicitShape.class).readValue(JSON));
    }

    @Test
    void explicitImplementationOverridesInheritedDeserializeAs() {
        assertEquals(new DefaultShape(42), MAPPER.readValue(JSON, OtherShape.class));
        assertEquals(new ExplicitOtherShape(42), MAPPER.readValue(JSON, ExplicitOtherShape.class));
    }

    @Test
    void localDeserializeAsStillApplies() {
        assertEquals(new SelectedShape(42), MAPPER.readValue(JSON, Selected.class));
    }

    @Test
    void incompatibleDirectMixInStillFails() {
        ObjectMapper mapper = jsonMapperBuilder().addMixIn(ExplicitShape.class, Shape.class).build();
        DatabindException e = assertThrows(DatabindException.class,
                () -> mapper.readValue(JSON, ExplicitShape.class));
        verifyException(e, "Failed to narrow type");
    }

    @Test
    void invalidSupertypeMappingStillFails() {
        DatabindException e = assertThrows(DatabindException.class,
                () -> MAPPER.readValue(JSON, InvalidImplementation.class));
        verifyException(e, "Failed to narrow type");
    }
}
