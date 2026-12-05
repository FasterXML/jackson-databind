package tools.jackson.databind.convert;

import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.core.exc.StreamReadException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;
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
    public void nestedArrayViaConvertValue() throws Exception {
        JsonNode tree = MAPPER.readTree(NESTED);
        _verifyStartArrayFailure(() -> MAPPER.convertValue(tree, STRING_LIST));
    }

    @Test
    public void nestedArrayViaReadValue() throws Exception {
        _verifyStartArrayFailure(() -> MAPPER.readValue(NESTED, STRING_LIST));
        _verifyStartArrayFailure(() -> MAPPER.readValue("""
                [["a"]]
                """, STRING_LIST));
    }

    @Test
    public void nestedArrayWithoutTrailingTokenCheck() throws Exception {
        _verifyStartArrayFailure(() -> MAPPER.readerFor(STRING_LIST)
                .without(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .readValue(NESTED));
    }

    // Failure must be for the START_ARRAY, not for running out of input after it
    @Test
    public void truncatedNestedArray() throws Exception {
        _verifyStartArrayFailure(() -> MAPPER.readValue("[[", STRING_LIST));
    }

    // With empty-Array coercion enabled, parser must look past START_ARRAY, so
    // truncated input fails as such: but must still fail
    @Test
    public void truncatedNestedArrayWithEmptyArrayCoercion() throws Exception {
        JsonMapper mapper = JsonMapper.builder()
                .withCoercionConfig(LogicalType.Collection, cfg ->
                        cfg.setCoercion(CoercionInputShape.EmptyArray, CoercionAction.AsNull))
                .build();
        assertThrows(StreamReadException.class, () -> mapper.readValue("[[", STRING_LIST));
    }

    // Allowing coercion of an empty Array must not let non-empty one through
    @Test
    public void nestedArrayWithEmptyArrayCoercion() throws Exception {
        JsonMapper mapper = JsonMapper.builder()
                .withCoercionConfig(LogicalType.Collection, cfg ->
                        cfg.setCoercion(CoercionInputShape.EmptyArray, CoercionAction.AsNull))
                .build();
        List<String> result = mapper.readValue("""
                [[],"c"]
                """, STRING_LIST);
        assertEquals(2, result.size());
        assertNull(result.get(0));
        assertEquals("c", result.get(1));

        _verifyStartArrayFailure(() -> mapper.readValue(NESTED, STRING_LIST));
    }

    // Problem handler providing the value must not leave rest of the nested Array
    // to be read as elements of the outer Collection, whether or not parser was
    // advanced into the nested Array (for empty-Array check) before handler call
    @Test
    public void nestedArrayWithProblemHandler() throws Exception {
        _verifyProblemHandler(false, false);
        _verifyProblemHandler(false, true);
        _verifyProblemHandler(true, false);
        _verifyProblemHandler(true, true);
    }

    private void _verifyProblemHandler(boolean coerceEmptyArray, boolean handlerSkips)
        throws Exception
    {
        JsonMapper.Builder b = JsonMapper.builder()
                .addHandler(new DeserializationProblemHandler() {
                    @Override
                    public Object handleUnexpectedToken(DeserializationContext ctxt,
                            JavaType targetType, JsonToken t, JsonParser p, String failureMsg)
                    {
                        if (handlerSkips || p.currentToken() == JsonToken.START_ARRAY) {
                            p.skipChildren();
                        }
                        return "X";
                    }
                });
        if (coerceEmptyArray) {
            b = b.withCoercionConfig(LogicalType.Collection, cfg ->
                    cfg.setCoercion(CoercionInputShape.EmptyArray, CoercionAction.AsNull));
        }
        JsonMapper mapper = b.build();
        for (String doc : new String[] {
                NESTED,
                """
                [[["a"],{"b":["d"]}],"c"]
                """,
                """
                [[{"a":[1]},"b",[]],"c"]
                """
        }) {
            assertEquals(List.of("X", "c"), mapper.readValue(doc, STRING_LIST), doc);
            assertEquals(List.of("X", "c"),
                    mapper.convertValue(mapper.readTree(doc), STRING_LIST), doc);
        }
    }

    private void _verifyStartArrayFailure(Runnable r) {
        MismatchedInputException e = assertThrows(MismatchedInputException.class, r::run);
        assertEquals(String.class, e.getTargetType());
        verifyException(e, "from Array value (token `JsonToken.START_ARRAY`)");
    }
}
