package tools.jackson.databind.deser.dos;

import org.junit.jupiter.api.Test;

import tools.jackson.core.StreamReadConstraints;
import tools.jackson.databind.*;

import static org.junit.jupiter.api.Assertions.assertTrue;

import static tools.jackson.databind.deser.dos.DeepNestingTestUtil.*;

// [databind#3397], wrt JsonNode
public class DeepJsonNodeDeser3397Test
{
    // 28-Mar-2021, tatu: Used to fail at 5000 for tree/object,
    // 8000 for tree/array, before work on iterative JsonNode deserializer
    // ... currently gets a bit slow at 1M but passes.
    // But test with 100k as practical limit, to guard against regression
//    private final static int TOO_DEEP_NESTING = 1_000_000;
    private final static int TOO_DEEP_NESTING = StreamReadConstraints.DEFAULT_MAX_DEPTH * 10;

    private final ObjectMapper MAPPER = unconstrainedReadMapper();

    @Test
    public void testTreeWithArrayAndObject() throws Exception
    {
        assertTrue(MAPPER.readTree(nestedArrayDoc(TOO_DEEP_NESTING)).isArray());
        assertTrue(MAPPER.readTree(nestedObjectDoc(TOO_DEEP_NESTING)).isObject());
    }
}
