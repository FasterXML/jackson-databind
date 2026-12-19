package tools.jackson.databind.convert;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

import static org.junit.jupiter.api.Assertions.*;

import static tools.jackson.databind.convert.CoercionTestUtil.coercionMapper;
import static tools.jackson.databind.convert.CoercionTestUtil.verifyCoerceFail;
import static tools.jackson.databind.testutil.DatabindTestUtil.*;

public class CoerceIntToFloatTest
{
    private final ObjectMapper DEFAULT_MAPPER = newJsonMapper();

    private final ObjectMapper MAPPER_TO_FAIL = coercionMapper(LogicalType.Float,
            CoercionInputShape.Integer, CoercionAction.Fail);

    private final ObjectMapper MAPPER_TRY_CONVERT = coercionMapper(LogicalType.Float,
            CoercionInputShape.Integer, CoercionAction.TryConvert);

    private final ObjectMapper MAPPER_TO_NULL = coercionMapper(LogicalType.Float,
            CoercionInputShape.Integer, CoercionAction.AsNull);

    private final ObjectMapper MAPPER_TO_EMPTY = coercionMapper(LogicalType.Float,
            CoercionInputShape.Integer, CoercionAction.AsEmpty);

    private final ObjectMapper LEGACY_SCALAR_COERCION_FAIL = jsonMapperBuilder()
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .build();

    @Test
    public void testDefaultIntToFloatCoercion() throws Exception
    {
        assertSuccessfulIntToFloatConversionsWith(DEFAULT_MAPPER);
    }

    @Test
    public void testCoerceConfigToConvert() throws Exception
    {
        assertSuccessfulIntToFloatConversionsWith(MAPPER_TRY_CONVERT);
    }

    @Test
    public void testCoerceConfigToNull() throws Exception
    {
        assertNull(MAPPER_TO_NULL.readValue("1", Float.class));
        // `null` not possible for primitives, must use empty (aka default) value
        assertEquals(0.0f, MAPPER_TO_NULL.readValue("-2", Float.TYPE));
        {
            FloatWrapper w = MAPPER_TO_NULL.readValue("{\"f\": -5}", FloatWrapper.class);
            assertEquals(0.0f, w.f);
            float[] arr = MAPPER_TO_NULL.readValue("[ 2 ]", float[].class);
            assertEquals(1, arr.length);
            assertEquals(0.0f, arr[0]);
        }

        assertNull(MAPPER_TO_NULL.readValue("-1", Double.class));
        assertEquals(0.0d, MAPPER_TO_NULL.readValue("4", Double.TYPE));
        {
            DoubleWrapper w = MAPPER_TO_NULL.readValue("{\"d\": 2}", DoubleWrapper.class);
            assertEquals(0.0d, w.d);
            double[] arr = MAPPER_TO_NULL.readValue("[ -7 ]", double[].class);
            assertEquals(1, arr.length);
            assertEquals(0.0d, arr[0]);
        }

        assertNull(MAPPER_TO_NULL.readValue("420", BigDecimal.class));
        {
            BigDecimal[] arr = MAPPER_TO_NULL.readValue("[ 420 ]", BigDecimal[].class);
            assertEquals(1, arr.length);
            assertNull(arr[0]);
        }
    }

    @Test
    public void testCoerceConfigToEmpty() throws Exception
    {
        assertEquals(0.0f, MAPPER_TO_EMPTY.readValue("3", Float.class));
        assertEquals(0.0f, MAPPER_TO_EMPTY.readValue("-2", Float.TYPE));
        {
            FloatWrapper w = MAPPER_TO_EMPTY.readValue("{\"f\": -5}", FloatWrapper.class);
            assertEquals(0.0f, w.f);
            float[] arr = MAPPER_TO_EMPTY.readValue("[ 2 ]", float[].class);
            assertEquals(1, arr.length);
            assertEquals(0.0f, arr[0]);
        }

        assertEquals(0.0d, MAPPER_TO_EMPTY.readValue("-1", Double.class));
        assertEquals(0.0d, MAPPER_TO_EMPTY.readValue("-5", Double.TYPE));
        {
            DoubleWrapper w = MAPPER_TO_EMPTY.readValue("{\"d\": 2}", DoubleWrapper.class);
            assertEquals(0.0d, w.d);
            double[] arr = MAPPER_TO_EMPTY.readValue("[ -2 ]", double[].class);
            assertEquals(1, arr.length);
            assertEquals(0.0d, arr[0]);
        }

        assertEquals(BigDecimal.valueOf(0), MAPPER_TO_EMPTY.readValue("3643", BigDecimal.class));
    }

    @Test
    public void testCoerceConfigToFail() throws Exception
    {
        verifyCoerceFail(MAPPER_TO_FAIL, "Integer", Float.class, "3");
        verifyCoerceFail(MAPPER_TO_FAIL, "Integer", Float.TYPE, "-2");
        verifyCoerceFail(MAPPER_TO_FAIL, "Integer", FloatWrapper.class, "{\"f\": -5}", "float");
        verifyCoerceFail(MAPPER_TO_FAIL, "Integer", float[].class, "[ 2 ]", "to `float` value");

        verifyCoerceFail(MAPPER_TO_FAIL, "Integer", Double.class, "-1");
        verifyCoerceFail(MAPPER_TO_FAIL, "Integer", Double.TYPE, "4");
        verifyCoerceFail(MAPPER_TO_FAIL, "Integer", DoubleWrapper.class, "{\"d\": 2}", "double");
        verifyCoerceFail(MAPPER_TO_FAIL, "Integer", double[].class, "[ -2 ]", "to `double` value");

        verifyCoerceFail(MAPPER_TO_FAIL, "Integer", BigDecimal.class, "73455342");
    }

    @Test
    public void testLegacyConfiguration() throws Exception
    {
        assertSuccessfulIntToFloatConversionsWith(LEGACY_SCALAR_COERCION_FAIL);
    }

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */

    private void assertSuccessfulIntToFloatConversionsWith(ObjectMapper objectMapper)
            throws Exception
    {
        assertEquals(3.0f, objectMapper.readValue("3", Float.class));
        assertEquals(-2.0f, objectMapper.readValue("-2", Float.TYPE));
        {
            FloatWrapper w = objectMapper.readValue("{\"f\": -5}", FloatWrapper.class);
            assertEquals(-5.0f, w.f);
            float[] arr = objectMapper.readValue("[ 2 ]", float[].class);
            assertEquals(2.0f, arr[0]);
        }

        assertEquals(-1.0d, objectMapper.readValue("-1", Double.class));
        assertEquals(4.0d, objectMapper.readValue("4", Double.TYPE));
        {
            DoubleWrapper w = objectMapper.readValue("{\"d\": 2}", DoubleWrapper.class);
            assertEquals(2.0d, w.d);
            double[] arr = objectMapper.readValue("[ -2 ]", double[].class);
            assertEquals(-2.0d, arr[0]);
        }

        BigDecimal biggie = objectMapper.readValue("423451233", BigDecimal.class);
        assertEquals(BigDecimal.valueOf(423451233.0d), biggie);
    }

}
