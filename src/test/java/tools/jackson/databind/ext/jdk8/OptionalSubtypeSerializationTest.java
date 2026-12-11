package tools.jackson.databind.ext.jdk8;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Test for <a href="https://github.com/FasterXML/jackson-databind/issues/5616">
 * [databind#5616]: ObjectWriter Serializes Optionals with SubTypes Incompletely
 * </a>
 * <p>
 * When serializing an {@code Optional<Supertype>} with a {@code TypeReference},
 * subtype-specific properties should be included in the output.
 */
public class OptionalSubtypeSerializationTest extends DatabindTestUtil
{
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Supertype.Subtype.class, name = "subtype"),
    })
    interface Supertype {
        class Subtype implements Supertype {
            public String content = "hello";
        }
    }

    private final ObjectMapper MAPPER = newJsonMapper();

    // [databind#5616]: List<Supertype> works correctly (baseline test)
    // [databind#5616]: Optional<Supertype> lost subtype properties
    @Test
    public void testOptionalWithSubtypeProperties() throws Exception
    {
        Supertype object = new Supertype.Subtype();

        // Optional<Supertype>: subtype property "content" must be included
        assertEquals("{\"@type\":\"subtype\",\"content\":\"hello\"}",
                MAPPER.writerFor(new TypeReference<Optional<Supertype>>() {})
                    .writeValueAsString(Optional.of(object)));

        // ... same as with List<Supertype>
        assertEquals("[{\"@type\":\"subtype\",\"content\":\"hello\"}]",
                MAPPER.writerFor(new TypeReference<List<Supertype>>() {})
                    .writeValueAsString(List.of(object)));

        // ... and direct serialization
        assertEquals("{\"@type\":\"subtype\",\"content\":\"hello\"}",
                MAPPER.writeValueAsString(object));

        // Without TypeReference, serialized based on actual runtime type
        // which is Subtype, so @type is not needed (not serializing as Supertype)
        assertEquals("{\"content\":\"hello\"}", MAPPER.writeValueAsString(Optional.of(object)));
    }
}
