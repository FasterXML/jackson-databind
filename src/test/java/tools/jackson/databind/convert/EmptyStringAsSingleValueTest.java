package tools.jackson.databind.convert;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonCreator;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.testutil.DatabindTestUtil.*;

// [databind#3418]: Coercion from empty String to Collection<String>, with
// `DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY`
public class EmptyStringAsSingleValueTest
{
    static final class StringWrapper {
        private final String s;

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public StringWrapper(String s) {
            this.s = s;
        }

        @Override
        public String toString() {
            return "StringWrapper{" + s + "}";
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof StringWrapper sw && sw.s.equals(s);
        }

        @Override
        public int hashCode() {
            return s.hashCode();
        }
    }

    private final ObjectMapper NORMAL_MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
            .build();

    private final ObjectMapper COERCION_MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        // same as XmlMapper
            .withCoercionConfigDefaults(h -> {
                h.setAcceptBlankAsEmpty(true)
                    .setCoercion(CoercionInputShape.EmptyString, CoercionAction.AsEmpty);
            })
            .build();

    private final static TypeReference<List<String>> LIST_OF_STRING = new TypeReference<>() {};
    private final static TypeReference<List<StringWrapper>> LIST_OF_WRAPPER = new TypeReference<>() {};

    // NO coercion: empty or blank String input becomes the single element, both via
    // StringCollectionDeserializer / StringArrayDeserializer (for `String` elements)
    // and via normal CollectionDeserializer / ObjectArrayDeserializer (for `StringWrapper`)
    @Test
    public void testEmptyOrBlankAsSingleValue() throws Exception {
        for (String str : new String[] { "", " " }) {
            final String json = q(str);
            assertEquals(Collections.singletonList(str),
                    NORMAL_MAPPER.readValue(json, LIST_OF_STRING));
            assertEquals(Collections.singletonList(new StringWrapper(str)),
                    NORMAL_MAPPER.readValue(json, LIST_OF_WRAPPER));
            assertArrayEquals(new String[] { str },
                    NORMAL_MAPPER.readValue(json, String[].class));
            assertArrayEquals(new StringWrapper[] { new StringWrapper(str) },
                    NORMAL_MAPPER.readValue(json, StringWrapper[].class));
        }
    }

    // YES coercion: empty or blank String input, as well as empty Array,
    // become empty List / array
    @Test
    public void testCoercedEmptyOrBlankAsEmpty() throws Exception {
        for (String json : new String[] { q(""), q(" "), "[]" }) {
            assertEquals(Collections.emptyList(),
                    COERCION_MAPPER.readValue(json, LIST_OF_STRING));
            assertEquals(Collections.emptyList(),
                    COERCION_MAPPER.readValue(json, LIST_OF_WRAPPER));
            assertArrayEquals(new String[0],
                    COERCION_MAPPER.readValue(json, String[].class));
            assertArrayEquals(new StringWrapper[0],
                    COERCION_MAPPER.readValue(json, StringWrapper[].class));
        }
    }
}
