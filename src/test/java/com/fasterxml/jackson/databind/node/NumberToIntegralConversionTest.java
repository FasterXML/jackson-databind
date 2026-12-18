package com.fasterxml.jackson.databind.node;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

// for [databind#2885]
public class NumberToIntegralConversionTest extends DatabindTestUtil
{
    private final ObjectMapper MAPPER = sharedMapper();
    private final JsonNodeFactory NODES = MAPPER.getNodeFactory();

    @Test
    public void testFloatToIntegrals() throws Exception
    {
        assertTrue(NODES.numberNode(0f).canConvertToExactIntegral());
        assertTrue(NODES.numberNode((float) 0).canConvertToExactIntegral());
        assertTrue(NODES.numberNode(0.000f).canConvertToExactIntegral());

        assertFalse(NODES.numberNode(0.001f).canConvertToExactIntegral());
        assertFalse(NODES.numberNode(0.25f).canConvertToExactIntegral());
    }

    // [databind#6493]: integral values outside of `int` range
    @Test
    public void floatOutsideIntRangeToIntegrals() throws Exception
    {
        // First `float`s past either end of `int` range
        _verifyFloatExactIntegral(true, Math.nextUp((float) Integer.MAX_VALUE));
        _verifyFloatExactIntegral(true, Math.nextDown((float) Integer.MIN_VALUE));

        // and then all the way past `long` range
        for (int exp = 31; exp <= Float.MAX_EXPONENT; ++exp) {
            final float f = Math.scalb(1f, exp);
            _verifyFloatExactIntegral(true, f);
            _verifyFloatExactIntegral(true, -f);
        }
        _verifyFloatExactIntegral(true, Float.MAX_VALUE);
    }

    // [databind#6493]: fractions still need to be detected
    @Test
    public void floatWithFractionToIntegrals() throws Exception
    {
        // Above 2^23 `float` has no bits left for fraction
        final float firstWithoutFraction = Math.scalb(1f, 23);
        _verifyFloatExactIntegral(true, firstWithoutFraction);
        _verifyFloatExactIntegral(false, Math.nextDown(firstWithoutFraction));
        _verifyFloatExactIntegral(false, -Math.nextDown(firstWithoutFraction));

        _verifyFloatExactIntegral(false, 1.5f);
        _verifyFloatExactIntegral(false, -2.5f);
        _verifyFloatExactIntegral(false, Float.MIN_VALUE);
    }

    // `FloatNode` should agree with `DoubleNode` of the same value
    private void _verifyFloatExactIntegral(boolean expected, float value)
    {
        assertEquals(expected, NODES.numberNode(value).canConvertToExactIntegral(),
                () -> "FloatNode, value: "+value);
        assertEquals(expected, NODES.numberNode((double) value).canConvertToExactIntegral(),
                () -> "DoubleNode, value: "+value);
    }

    @Test
    public void testDoubleToIntegrals() throws Exception
    {
        assertTrue(NODES.numberNode(0d).canConvertToExactIntegral());
        assertTrue(NODES.numberNode((double) 0).canConvertToExactIntegral());
        assertTrue(NODES.numberNode(0.000d).canConvertToExactIntegral());
        assertTrue(NODES.numberNode((double) Integer.MAX_VALUE).canConvertToExactIntegral());
        assertTrue(NODES.numberNode((double) Integer.MIN_VALUE).canConvertToExactIntegral());

        assertFalse(NODES.numberNode(0.001d).canConvertToExactIntegral());
        assertFalse(NODES.numberNode(0.25d).canConvertToExactIntegral());

        assertFalse(NODES.numberNode(12000000.5d).canConvertToExactIntegral());
    }

    @Test
    public void testNaNsToIntegrals() throws Exception
    {
        assertFalse(NODES.numberNode(Float.NaN).canConvertToExactIntegral());
        assertFalse(NODES.numberNode(Float.NEGATIVE_INFINITY).canConvertToExactIntegral());
        assertFalse(NODES.numberNode(Float.POSITIVE_INFINITY).canConvertToExactIntegral());

        assertFalse(NODES.numberNode(Double.NaN).canConvertToExactIntegral());
        assertFalse(NODES.numberNode(Double.NEGATIVE_INFINITY).canConvertToExactIntegral());
        assertFalse(NODES.numberNode(Double.POSITIVE_INFINITY).canConvertToExactIntegral());
    }

    @Test
    public void testBigDecimalToIntegrals() throws Exception
    {
        assertTrue(NODES.numberNode(BigDecimal.ZERO).canConvertToExactIntegral());
        assertTrue(NODES.numberNode(BigDecimal.TEN).canConvertToExactIntegral());
        assertTrue(NODES.numberNode(BigDecimal.valueOf(Integer.MAX_VALUE)).canConvertToExactIntegral());
        assertTrue(NODES.numberNode(BigDecimal.valueOf(Integer.MIN_VALUE)).canConvertToExactIntegral());
        assertTrue(NODES.numberNode(BigDecimal.valueOf(Long.MAX_VALUE)).canConvertToExactIntegral());
        assertTrue(NODES.numberNode(BigDecimal.valueOf(Long.MIN_VALUE)).canConvertToExactIntegral());

        assertFalse(NODES.numberNode(BigDecimal.valueOf(0.001)).canConvertToExactIntegral());
        assertFalse(NODES.numberNode(BigDecimal.valueOf(0.25)).canConvertToExactIntegral());

        assertFalse(NODES.numberNode(BigDecimal.valueOf(12000000.5)).canConvertToExactIntegral());
    }
}
