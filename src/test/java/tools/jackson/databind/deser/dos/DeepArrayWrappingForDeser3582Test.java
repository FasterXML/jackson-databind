package tools.jackson.databind.deser.dos;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertThrows;

import static tools.jackson.databind.deser.dos.DeepNestingTestUtil.nestedDoc;
import static tools.jackson.databind.testutil.DatabindTestUtil.jsonMapperBuilder;
import static tools.jackson.databind.testutil.DatabindTestUtil.verifyException;

public class DeepArrayWrappingForDeser3582Test
{
    // 23-Aug-2022, tatu: Before fix, failed with 5000
    private final static int TOO_DEEP_NESTING = 9999;

    private final ObjectMapper MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
            .build();

    @Test
    public void testArrayWrapping() throws Exception
    {
        final String doc = nestedDoc(TOO_DEEP_NESTING, "[ ", "] ", "{}");
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> MAPPER.readValue(doc, DatabindTestUtil.Point.class));
        verifyException(e, "Cannot deserialize");
        verifyException(e, "nested Array");
        verifyException(e, "only single");
    }
}
