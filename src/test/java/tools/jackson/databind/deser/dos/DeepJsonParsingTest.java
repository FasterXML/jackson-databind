package tools.jackson.databind.deser.dos;

import org.junit.jupiter.api.Test;

import tools.jackson.core.JsonParser;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.exc.StreamConstraintsException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import static tools.jackson.databind.deser.dos.DeepNestingTestUtil.*;

public class DeepJsonParsingTest extends DatabindTestUtil
{
    private final static int DEFAULT_MAX_DEPTH = StreamReadConstraints.DEFAULT_MAX_DEPTH;
    private final static int TOO_DEEP_NESTING = DEFAULT_MAX_DEPTH + 1;

    private final ObjectMapper unconstrainedMapper = unconstrainedReadMapper();
    private final ObjectMapper defaultMapper = JsonMapper.builder().build();

    @Test
    public void testParseWithDefaultConfig() throws Exception
    {
        for (String doc : new String[] {
                nestedArrayDoc(TOO_DEEP_NESTING), nestedObjectDoc(TOO_DEEP_NESTING) }) {
            StreamConstraintsException e = assertThrows(StreamConstraintsException.class,
                    () -> _parseAll(defaultMapper, doc));
            assertThat(e.getMessage())
                .startsWith("Document nesting depth ("+(DEFAULT_MAX_DEPTH+1)
                    +") exceeds the maximum allowed ("+DEFAULT_MAX_DEPTH);
        }
    }

    @Test
    public void testParseWithUnconstrainedConfig() throws Exception
    {
        _parseAll(unconstrainedMapper, nestedArrayDoc(TOO_DEEP_NESTING));
        _parseAll(unconstrainedMapper, nestedObjectDoc(TOO_DEEP_NESTING));
    }

    private void _parseAll(ObjectMapper mapper, String doc) throws Exception
    {
        try (JsonParser p = mapper.createParser(doc)) {
            while (p.nextToken() != null) { }
        }
    }
}
