package tools.jackson.databind.convert;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.core.exc.StreamReadException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.deser.DeserializationProblemHandler;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.type.LogicalType;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.testutil.DatabindTestUtil.*;

/**
 * Tests for [databind#6529]: a non-empty nested JSON Array must not be accepted
 * as a {@code String} element of a {@code Collection<String>} (its contents were
 * read into the outer Collection, and its {@code END_ARRAY} ended the outer one).
 */
public class NestedArrayForStringCollection6529Test
{
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() { };

    private static final String NESTED = """
            [["a","b"],"c"]
            """;

    private final JsonMapper MAPPER = newJsonMapper();

    @Test
    public void nestedArrayFails() {
        _verifyStartArrayFailure(() -> MAPPER.readValue(NESTED, STRING_LIST));
        _verifyStartArrayFailure(() -> MAPPER.readValue("""
                [["a"]]
                """, STRING_LIST));
        _verifyStartArrayFailure(() -> MAPPER.readerFor(STRING_LIST)
                .without(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .readValue(NESTED));
        _verifyStartArrayFailure(() -> MAPPER.convertValue(MAPPER.readTree(NESTED), STRING_LIST));
        // Failure must be for the START_ARRAY, not for running out of input after it
        _verifyStartArrayFailure(() -> MAPPER.readValue("[[", STRING_LIST));
    }

    // Allowing coercion of an empty Array must not let non-empty one through
    @Test
    public void nestedArrayWithEmptyArrayCoercion() {
        JsonMapper mapper = JsonMapper.builder()
                .withCoercionConfig(LogicalType.Collection, cfg ->
                        cfg.setCoercion(CoercionInputShape.EmptyArray, CoercionAction.AsNull))
                .build();
        assertEquals(Arrays.asList(null, "c"), mapper.readValue("""
                [[],"c"]
                """, STRING_LIST));
        _verifyStartArrayFailure(() -> mapper.readValue(NESTED, STRING_LIST));
        // Parser must look past START_ARRAY to check for emptiness, so truncated
        // input fails as such
        assertThrows(StreamReadException.class, () -> mapper.readValue("[[", STRING_LIST));
    }

    // Problem handler is called at START_ARRAY of the nested Array; if it consumes
    // the nested Array (as per handler contract), value it provides is used
    @Test
    public void nestedArrayWithProblemHandler() {
        JsonMapper mapper = JsonMapper.builder()
                .addHandler(new DeserializationProblemHandler() {
                    @Override
                    public Object handleUnexpectedToken(DeserializationContext ctxt,
                            JavaType targetType, JsonToken t, JsonParser p, String failureMsg) {
                        assertEquals(JsonToken.START_ARRAY, p.currentToken());
                        p.skipChildren();
                        return "X";
                    }
                })
                .build();
        final String doc = """
                [[["a"],{"b":["d"]}],"c"]
                """;
        assertEquals(List.of("X", "c"), mapper.readValue(doc, STRING_LIST));
        assertEquals(List.of("X", "c"), mapper.convertValue(mapper.readTree(doc), STRING_LIST));
    }

    private void _verifyStartArrayFailure(Executable e) {
        MismatchedInputException ex = assertThrows(MismatchedInputException.class, e);
        assertEquals(String.class, ex.getTargetType());
        verifyException(ex, "from Array value (token `JsonToken.START_ARRAY`)");
    }
}
