package tools.jackson.databind.deser.dos;

import java.util.Date;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;
import tools.jackson.databind.exc.MismatchedInputException;

import static org.junit.jupiter.api.Assertions.assertThrows;

import static tools.jackson.databind.deser.dos.DeepNestingTestUtil.nestedDoc;
import static tools.jackson.databind.testutil.DatabindTestUtil.jsonMapperBuilder;
import static tools.jackson.databind.testutil.DatabindTestUtil.verifyException;

public class DeepArrayWrappingForDeser3590Test
{
    // 05-Sep-2022, tatu: Before fix, failed with 5000
    private final static int TOO_DEEP_NESTING = 9999;

    private final ObjectMapper MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
            .build();

    private final static String TOO_DEEP_DOC = nestedDoc(TOO_DEEP_NESTING, "[ ", "] ", "123");

    @Test
    public void testArrayWrappingForScalars() throws Exception
    {
        for (Class<?> cls : new Class<?>[] {
                Boolean.class, Boolean.TYPE,
                Byte.class, Byte.TYPE,
                Short.class, Short.TYPE,
                Integer.class, Integer.TYPE,
                Long.class, Long.TYPE,
                Float.class, Float.TYPE,
                Double.class, Double.TYPE,
                Date.class,
                // [databind#6712]
                OptionalInt.class, OptionalLong.class, OptionalDouble.class,
                StackTraceElement.class
        }) {
            MismatchedInputException e = assertThrows(MismatchedInputException.class,
                    () -> MAPPER.readValue(TOO_DEEP_DOC, cls), cls.getName());
            verifyException(e, "Cannot deserialize");
            verifyException(e, "nested Arrays not allowed");
        }
    }
}
