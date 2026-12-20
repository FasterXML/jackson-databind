package tools.jackson.databind.deser.dos;

import org.junit.jupiter.api.Test;

import tools.jackson.core.*;
import tools.jackson.core.exc.StreamConstraintsException;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import static tools.jackson.databind.deser.dos.DeepNestingTestUtil.*;

public class DeepJsonTreeTraversingTest extends DatabindTestUtil
{
    private final static int DEFAULT_MAX_DEPTH = StreamReadConstraints.DEFAULT_MAX_DEPTH;
    private final static int TOO_DEEP_NESTING = DEFAULT_MAX_DEPTH + 1;

    private final ObjectMapper unconstrainedMapper = unconstrainedReadMapper();
    private final ObjectMapper defaultMapper = JsonMapper.builder().build();

    @Test
    public void testTreeWithDefaultConfig() throws Exception
    {
        for (String doc : new String[] {
                nestedArrayDoc(TOO_DEEP_NESTING), nestedObjectDoc(TOO_DEEP_NESTING) }) {
            StreamConstraintsException e = assertThrows(StreamConstraintsException.class,
                    () -> defaultMapper.readTree(doc));
            assertThat(e.getMessage())
                .startsWith("Document nesting depth ("+(DEFAULT_MAX_DEPTH+1)
                        +") exceeds the maximum allowed ("+DEFAULT_MAX_DEPTH);
        }
    }

    @Test
    public void testTreeWithUnconstrainedConfig() throws Exception
    {
        for (String doc : new String[] {
                nestedArrayDoc(TOO_DEEP_NESTING), nestedObjectDoc(TOO_DEEP_NESTING) }) {
            JsonNode tree = unconstrainedMapper.readTree(doc);
            try (JsonParser p = tree.traverse(ObjectReadContext.empty())) {
                while (p.nextToken() != null) { }
            }
        }
    }
}
