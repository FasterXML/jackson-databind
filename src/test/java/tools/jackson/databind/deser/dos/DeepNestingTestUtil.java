package tools.jackson.databind.deser.dos;

import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Shared helpers for deeply nested document tests.
 */
final class DeepNestingTestUtil
{
    private DeepNestingTestUtil() { }

    /**
     * Mapper without limit on nesting depth for reading.
     */
    static ObjectMapper unconstrainedReadMapper() {
        return JsonMapper.builder(JsonFactory.builder()
                .streamReadConstraints(StreamReadConstraints.builder()
                        .maxNestingDepth(Integer.MAX_VALUE).build())
                .build())
                .build();
    }

    /**
     * Nested JSON Array document like {@code [ [ ... ] ]}
     */
    static String nestedArrayDoc(int nesting) {
        return nestedDoc(nesting, "[ ", "] ", null);
    }

    /**
     * Nested JSON Object document like {@code {"x":{"x":{ ... }}}}
     */
    static String nestedObjectDoc(int nesting) {
        return "{" + nestedDoc(nesting, "\"x\":{", "} ", null) + "}";
    }

    /**
     * @param content Optional content to add in the innermost level, if not {@code null}
     */
    static String nestedDoc(int nesting, String open, String close, String content) {
        StringBuilder sb = new StringBuilder(nesting * (open.length() + close.length()));
        for (int i = 0; i < nesting; ++i) {
            sb.append(open);
            if ((i & 31) == 0) {
                sb.append("\n");
            }
        }
        if (content != null) {
            sb.append("\n").append(content).append("\n");
        }
        for (int i = 0; i < nesting; ++i) {
            sb.append(close);
            if ((i & 31) == 0) {
                sb.append("\n");
            }
        }
        return sb.toString();
    }
}
