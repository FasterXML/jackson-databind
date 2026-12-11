package tools.jackson.databind.convert;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.type.LogicalType;

import static org.junit.jupiter.api.Assertions.assertThrows;

import static tools.jackson.databind.testutil.DatabindTestUtil.jsonMapperBuilder;
import static tools.jackson.databind.testutil.DatabindTestUtil.verifyException;

/**
 * Helper methods shared by coercion tests in this package.
 */
final class CoercionTestUtil
{
    private CoercionTestUtil() { }

    /**
     * Mapper with given coercion action configured for given input shape,
     * for given logical target type.
     */
    static ObjectMapper coercionMapper(LogicalType targetType,
            CoercionInputShape shape, CoercionAction action) {
        return jsonMapperBuilder()
                .withCoercionConfig(targetType, cfg -> cfg.setCoercion(shape, action))
                .build();
    }

    /**
     * Mapper with given coercion action configured for given input shape,
     * as the default for all target types.
     */
    static ObjectMapper coercionDefaultsMapper(CoercionInputShape shape,
            CoercionAction action) {
        return jsonMapperBuilder()
                .withCoercionConfigDefaults(cfg -> cfg.setCoercion(shape, action))
                .build();
    }

    /**
     * Verifies that reading {@code doc} as {@code targetType} fails due to
     * coercion of input (described as {@code inputDesc}, like "Integer") not
     * being allowed.
     */
    static void verifyCoerceFail(ObjectMapper m, String inputDesc,
            Class<?> targetType, String doc) {
        verifyCoerceFail(m.reader(), inputDesc, targetType, doc, targetType.getName());
    }

    static void verifyCoerceFail(ObjectMapper m, String inputDesc,
            Class<?> targetType, String doc, String targetTypeDesc) {
        verifyCoerceFail(m.reader(), inputDesc, targetType, doc, targetTypeDesc);
    }

    static void verifyCoerceFail(ObjectReader r, String inputDesc,
            Class<?> targetType, String doc) {
        verifyCoerceFail(r, inputDesc, targetType, doc, targetType.getName());
    }

    static void verifyCoerceFail(ObjectReader r, String inputDesc,
            Class<?> targetType, String doc, String targetTypeDesc)
    {
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> r.forType(targetType).readValue(doc),
                "Should not accept "+inputDesc+" for "+targetType.getName());
        verifyException(e, "Cannot coerce "+inputDesc);
        verifyException(e, targetTypeDesc);
    }
}
