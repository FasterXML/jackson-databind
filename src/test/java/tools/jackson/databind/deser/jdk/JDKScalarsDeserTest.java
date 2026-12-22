package tools.jackson.databind.deser.jdk;

import java.io.*;
import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.function.ToLongFunction;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.core.*;
import tools.jackson.core.exc.InputCoercionException;
import tools.jackson.databind.*;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.util.ClassUtil;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for verifying handling of simple basic non-structured
 * types; primitives (and/or their wrappers), Strings.
 */
public class JDKScalarsDeserTest
    extends DatabindTestUtil
{
    private final static String NAN_STRING = "NaN";

    final static class BooleanBean {
        boolean _v;
        void setV(boolean v) { _v = v; }
    }

    static class BooleanWrapper {
        public Boolean wrapper;
        public boolean primitive;

        protected Boolean ctor;

        @JsonCreator
        public BooleanWrapper(@JsonProperty("ctor") Boolean foo) {
            ctor = foo;
        }
    }

    static class IntBean {
        int _v;
        void setV(int v) { _v = v; }
    }

    static class LongBean {
        long _v;
        void setV(long v) { _v = v; }
    }

    final static class DoubleBean {
        double _v;
        void setV(double v) { _v = v; }
    }

    final static class FloatBean {
        float _v;
        void setV(float v) { _v = v; }
    }

    final static class CharacterBean {
        char _v;
        void setV(char v) { _v = v; }
        char getV() { return _v; }
    }

    final static class CharacterWrapperBean {
        Character _v;
        void setV(Character v) { _v = v; }
        Character getV() { return _v; }
    }

    /**
     * Also, let's ensure that it's ok to override methods.
     */
    static class IntBean2
        extends IntBean
    {
        @Override
        void setV(int v2) { super.setV(v2+1); }
    }

    static class PrimitivesBean
    {
        public boolean booleanValue = true;
        public byte byteValue = 3;
        public char charValue = 'a';
        public short shortValue = 37;
        public int intValue = 1;
        public long longValue = 100L;
        public float floatValue = 0.25f;
        public double doubleValue = -1.0;

        public void setIntValue(int v) { intValue = v; }
        public void setLongValue(long v) { longValue = v; }
        public void setDoubleValue(double v) { doubleValue = v; }
    }

    static class WrappersBean
    {
        public Boolean booleanValue;
        public Byte byteValue;
        public Character charValue;
        public Short shortValue;
        public Integer intValue;
        public Long longValue;
        public Float floatValue;
        public Double doubleValue;

        public void setIntValue(Integer v) { intValue = v; }
        public void setDoubleValue(Double v) { doubleValue = v; }
    }

    // [databind#2101]
    static class PrimitiveCreatorBean
    {
        @JsonCreator
        public PrimitiveCreatorBean(@JsonProperty(value="a",required=true) int a,
                @JsonProperty(value="b",required=true) int b) { }
    }

    // [databind#2197]
    static class VoidBean {
        public Void value;
    }

    // [databind#4858] Changes defaults for 3.0 so ensure configs work for 2.x and 3.x
    private final ObjectMapper MAPPER = jsonMapperBuilder()
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    /*
    /**********************************************************
    /* Scalar tests for boolean
    /**********************************************************
     */

    @Test
    public void booleans() throws Exception
    {
        // first, simple case:
        BooleanBean result = MAPPER.readValue("{\"v\":true}", BooleanBean.class);
        assertTrue(result._v);
        result = MAPPER.readValue("{\"v\":null}", BooleanBean.class);
        assertNotNull(result);
        assertFalse(result._v);
        result = MAPPER.readValue("{\"v\":1}", BooleanBean.class);
        assertNotNull(result);
        assertTrue(result._v);

        // should work with arrays too..
        boolean[] array = MAPPER.readValue("[ null, false ]", boolean[].class);
        assertNotNull(array);
        assertEquals(2, array.length);
        assertFalse(array[0]);
        assertFalse(array[1]);

        // and with wrapper
        assertEquals(Boolean.TRUE, MAPPER.readValue("true", Boolean.class));
        assertEquals(Boolean.FALSE, MAPPER.readValue("false", Boolean.class));
    }

    /*
    /**********************************************************
    /* Scalar tests for integral types
    /**********************************************************
     */

    @Test
    public void integralWrappers() throws Exception
    {
        assertEquals(Byte.valueOf((byte)-42), MAPPER.readValue("   -42\t", Byte.class));
        assertEquals(Short.valueOf((short)37), MAPPER.readValue("37", Short.class));
        assertEquals(Integer.valueOf(-42), MAPPER.readValue("   -42\t", Integer.class));
        assertEquals(Long.valueOf(12345678901L), MAPPER.readValue("12345678901", Long.class));

        // Also: should be able to coerce floats, strings:
        assertEquals(Byte.valueOf((byte)-12), MAPPER.readValue(" \"-12\"", Byte.class));
        assertEquals(Byte.valueOf((byte)39), MAPPER.readValue(" 39.07", Byte.class));
        assertEquals(Short.valueOf((short)-1009), MAPPER.readValue(" \"-1009\"", Short.class));
        assertEquals(Short.valueOf((short)-12), MAPPER.readValue("-12.9", Short.class));
        assertEquals(Integer.valueOf(-1200), MAPPER.readValue(" \"-1200\"", Integer.class));
        assertEquals(Integer.valueOf(39), MAPPER.readValue(" 39.07", Integer.class));
        assertEquals(Long.valueOf(-9876), MAPPER.readValue(" \"-9876\"", Long.class));
        assertEquals(Long.valueOf(1918), MAPPER.readValue("1918.3", Long.class));
    }

    // [databind#5240]: float-to-Byte overflow must not silently wrap-around
    @Test
    public void byteFromFloatOverflow() throws Exception
    {
        // Values outside [-128, 255] (the supported byte/unsigned-byte range)
        // should fail rather than be silently truncated to a byte.
        for (String value : new String[] { "300.5", "-200.5" }) {
            // Wrapper Byte:
            InputCoercionException e = assertThrows(InputCoercionException.class,
                    () -> MAPPER.readValue(value, Byte.class), value);
            verifyException(e, "out of range of `byte`");
            // Primitive byte (via property):
            e = assertThrows(InputCoercionException.class,
                    () -> MAPPER.readValue("{\"byteValue\":"+value+"}", PrimitivesBean.class), value);
            verifyException(e, "out of range of `byte`");
        }
    }

    @Test
    public void testCharacterWrapper() throws Exception
    {
        // First: canonical value is 1-char string
        assertEquals(Character.valueOf('a'), MAPPER.readValue(q("a"), Character.class));

        // But can also pass in ascii code
        Character result = MAPPER.readValue(" "+((int) 'X'), Character.class);
        assertEquals(Character.valueOf('X'), result);

        // 22-Jun-2020, tatu: one special case turns out to be white space;
        //    need to avoid considering it "blank" value
        assertEquals(Character.valueOf(' '), MAPPER.readValue(q(" "), Character.class));

        final CharacterWrapperBean wrapper = MAPPER.readValue("{\"v\":null}", CharacterWrapperBean.class);
        assertNotNull(wrapper);
        assertNull(wrapper.getV());

        try {
            MAPPER.readerFor(CharacterBean.class)
                .with(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                .readValue("{\"v\":null}");
            fail("Attempting to deserialize a 'null' JSON reference into a 'char' property did not throw an exception");
        } catch (MismatchedInputException e) {
            verifyException(e, "cannot map `null`");
        }
        final CharacterBean charBean = MAPPER.readerFor(CharacterBean.class)
                .without(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                .readValue("{\"v\":null}");
        assertNotNull(wrapper);
        assertEquals('\u0000', charBean.getV());
    }

    @Test
    public void intAndLongPrimitives() throws Exception
    {
        _testIntegralPrimitive(IntBean.class, int[].class, b -> ((IntBean) b)._v);
        _testIntegralPrimitive(LongBean.class, long[].class, b -> ((LongBean) b)._v);
    }

    private void _testIntegralPrimitive(Class<?> beanType, Class<?> arrayType,
            ToLongFunction<Object> getter) throws Exception
    {
        // first, simple case:
        Object result = MAPPER.readValue("{\"v\":3}", beanType);
        assertEquals(3L, getter.applyAsLong(result));

        result = MAPPER.readValue("{\"v\":null}", beanType);
        assertNotNull(result);
        assertEquals(0L, getter.applyAsLong(result));

        // should work with arrays too..
        Object array = MAPPER.readValue("[ null ]", arrayType);
        assertEquals(1, Array.getLength(array));
        assertEquals(0L, ((Number) Array.get(array, 0)).longValue());

        // [databind#381]
        assertThrows(MismatchedInputException.class,
                () -> MAPPER.readerFor(beanType)
                    .without(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                    .readValue("{\"v\":[3]}"),
                "Did not throw exception when reading a value from a single value array with the UNWRAP_SINGLE_VALUE_ARRAYS feature disabled");

        ObjectReader unwrappingR = MAPPER.readerFor(beanType)
                .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS);

        assertEquals(3L, getter.applyAsLong(unwrappingR.readValue("{\"v\":[3]}")));
        assertEquals(3L, getter.applyAsLong(unwrappingR.readValue("[{\"v\":[3]}]")));

        assertThrows(MismatchedInputException.class,
                () -> unwrappingR.readValue("[{\"v\":[3,3]}]"),
                "Did not throw exception while reading a value from a multi value array with UNWRAP_SINGLE_VALUE_ARRAY feature enabled");

        result = unwrappingR.readValue("{\"v\":[null]}");
        assertNotNull(result);
        assertEquals(0L, getter.applyAsLong(result));

        array = MAPPER.readerFor(arrayType)
                .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .readValue("[ [ null ] ]");
        assertEquals(1, Array.getLength(array));
        assertEquals(0L, ((Number) Array.get(array, 0)).longValue());
    }

    /**
     * Beyond simple case, let's also ensure that method overriding works as
     * expected.
     */
    @Test
    public void testIntWithOverride() throws Exception
    {
        IntBean2 result = MAPPER.readValue("{\"v\":8}", IntBean2.class);
        assertEquals(9, result._v);
    }

    /*
    /**********************************************************
    /* Scalar tests for floating point types
    /**********************************************************
     */

    @Test
    public void testDoublePrimitive() throws Exception
    {
        // first, simple case:
        // bit tricky with binary fps but...
        final double value = 0.016;
        DoubleBean result = MAPPER.readValue("{\"v\":"+value+"}", DoubleBean.class);
        assertEquals(value, result._v);
        // then [JACKSON-79]:
        result = MAPPER.readValue("{\"v\":null}", DoubleBean.class);
        assertNotNull(result);
        assertEquals(0.0, result._v);

        // should work with arrays too..
        double[] array = MAPPER.readValue("[ null ]", double[].class);
        assertNotNull(array);
        assertEquals(1, array.length);
        assertEquals(0.0, array[0]);
    }

    /* Note: dealing with floating-point values is tricky; not sure if
     * we can really use equality tests here... JDK does have decent
     * conversions though, to retain accuracy and round-trippability.
     * But still...
     */
    @Test
    public void floatAndDoubleWrappers() throws Exception
    {
        // Also: should be able to coerce floats, strings:
        String[] STRS = new String[] {
            "1.0", "0.0", "-0.3", "0.7", "42.012", "-999.0", NAN_STRING
        };

        for (String str : STRS) {
            final Float expF = Float.valueOf(str);
            final Double expD = Double.valueOf(str);

            if (NAN_STRING != str) {
                // First, as regular floating point value
                assertEquals(expF, MAPPER.readValue(str, Float.class));
                assertEquals(expD, MAPPER.readValue(str, Double.class));
            }

            // and then as coerced String:
            assertEquals(expF, MAPPER.readValue(" \""+str+"\"", Float.class));
            assertEquals(expD, MAPPER.readValue(" \""+str+"\"", Double.class));
        }
    }

    @Test
    public void testDoubleAsArray() throws Exception
    {
        final double value = 0.016;
        try {
            MAPPER.readerFor(DoubleBean.class)
                .without(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS)
                .readValue("{\"v\":[" + value + "]}");
            fail("Did not throw exception when reading a value from a single value array with the UNWRAP_SINGLE_VALUE_ARRAYS feature disabled");
        } catch (MismatchedInputException e) {
            verifyException(e, "value of type `double` from Array value");
        }

        ObjectReader unwrappingR = MAPPER.readerFor(DoubleBean.class)
                .with(DeserializationFeature.UNWRAP_SINGLE_VALUE_ARRAYS);

        DoubleBean result = unwrappingR.readValue("{\"v\":[" + value + "]}");
        assertEquals(value, result._v);

        result = unwrappingR.readValue("[{\"v\":[" + value + "]}]");
        assertEquals(value, result._v);

        try {
            unwrappingR.readValue("[{\"v\":[" + value + "," + value + "]}]");
            fail("Did not throw exception while reading a value from a multi value array with UNWRAP_SINGLE_VALUE_ARRAY feature enabled");
        } catch (MismatchedInputException e) {
            verifyException(e, "Unexpected token (`JsonToken.VALUE_NUMBER_FLOAT`)");
        }

        result = unwrappingR.readValue("{\"v\":[null]}");
        assertNotNull(result);
        assertEquals(0d, result._v);

        double[] array = unwrappingR.forType(double[].class)
                .readValue("[ [ null ] ]");
        assertNotNull(array);
        assertEquals(1, array.length);
        assertEquals(0d, array[0]);
    }

    /*
    /**********************************************************
    /* Scalar tests, other
    /**********************************************************
     */

    @Test
    public void testBase64Variants() throws Exception
    {
        final byte[] INPUT = utf8Bytes(
                "abcdefghijklmnopqrstuvwxyz1234567890abcdefghijklmnopqrstuvwxyz1234567890X");

        // default encoding is "MIME, no linefeeds", so:
        assertArrayEquals(INPUT, MAPPER.readValue(
                q("YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXoxMjM0NTY3ODkwYWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXoxMjM0NTY3ODkwWA=="),
                byte[].class));
        ObjectReader reader = MAPPER.readerFor(byte[].class);
        assertArrayEquals(INPUT, (byte[]) reader.with(Base64Variants.MIME_NO_LINEFEEDS).readValue(
                q("YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXoxMjM0NTY3ODkwYWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXoxMjM0NTY3ODkwWA=="
        )));

        // but others should be slightly different
        assertArrayEquals(INPUT, (byte[]) reader.with(Base64Variants.MIME).readValue(
                q("YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXoxMjM0NTY3ODkwYWJjZGVmZ2hpamtsbW5vcHFyc3R1\\ndnd4eXoxMjM0NTY3ODkwWA=="
        )));
        assertArrayEquals(INPUT, (byte[]) reader.with(Base64Variants.MODIFIED_FOR_URL).readValue(
                q("YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXoxMjM0NTY3ODkwYWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXoxMjM0NTY3ODkwWA"
        )));
        // PEM mandates 64 char lines:
        assertArrayEquals(INPUT, (byte[]) reader.with(Base64Variants.PEM).readValue(
                q("YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXoxMjM0NTY3ODkwYWJjZGVmZ2hpamts\\nbW5vcHFyc3R1dnd4eXoxMjM0NTY3ODkwWA=="
        )));
    }

    /*
    /**********************************************************
    /* Sequence tests
    /**********************************************************
     */

    /**
     * Then a unit test to verify that we can conveniently bind sequence of
     * space-separated simple values
     */
    @Test
    public void testSequenceOfInts() throws Exception
    {
        final int NR_OF_INTS = 100;

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < NR_OF_INTS; ++i) {
            sb.append(" ");
            sb.append(i);
        }
        ObjectMapper mapper = jsonMapperBuilder()
                .disable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .build();
        try (JsonParser p = mapper.createParser(sb.toString())) {
            for (int i = 0; i < NR_OF_INTS; ++i) {
                Integer result = mapper.readValue(p, Integer.class);
                assertEquals(Integer.valueOf(i), result);
            }
        }
    }

    /*
    /**********************************************************
    /* Empty String coercion, handling
    /**********************************************************
     */

    @Test
    public void emptyStringForWrappers() throws Exception
    {
        // char/Character is different... not sure if this should work or not:
        for (String prop : new String[] { "byteValue", "charValue", "shortValue", "intValue", "longValue",
                "floatValue", "doubleValue" }) {
            WrappersBean bean = MAPPER.readValue("{\""+prop+"\":\"\"}", WrappersBean.class);
            assertNull(bean.getClass().getField(prop).get(bean), prop);
        }
    }

    @Test
    public void emptyStringForPrimitives() throws Exception
    {
        PrimitivesBean bean = MAPPER.readValue("{\"booleanValue\":\"\"}", PrimitivesBean.class);
        assertFalse(bean.booleanValue);
        bean = MAPPER.readValue("{\"byteValue\":\"\"}", PrimitivesBean.class);
        assertEquals((byte) 0, bean.byteValue);
        bean = MAPPER.readValue("{\"charValue\":\"\"}", PrimitivesBean.class);
        assertEquals((char) 0, bean.charValue);
        bean = MAPPER.readValue("{\"shortValue\":\"\"}", PrimitivesBean.class);
        assertEquals((short) 0, bean.shortValue);
        bean = MAPPER.readValue("{\"intValue\":\"\"}", PrimitivesBean.class);
        assertEquals(0, bean.intValue);
        bean = MAPPER.readValue("{\"longValue\":\"\"}", PrimitivesBean.class);
        assertEquals(0L, bean.longValue);
        bean = MAPPER.readValue("{\"floatValue\":\"\"}", PrimitivesBean.class);
        assertEquals(0.0f, bean.floatValue);
        bean = MAPPER.readValue("{\"doubleValue\":\"\"}", PrimitivesBean.class);
        assertEquals(0.0, bean.doubleValue);
    }

    /*
    /**********************************************************
    /* Null handling for scalars in POJO
    /**********************************************************
     */

    @Test
    public void testNullForPrimitivesDefault() throws IOException
    {
        // by default, ok to rely on defaults
        PrimitivesBean bean = MAPPER.readValue(
                "{\"intValue\":null, \"booleanValue\":null, \"doubleValue\":null}",
                PrimitivesBean.class);
        assertNotNull(bean);
        assertEquals(0, bean.intValue);
        assertFalse(bean.booleanValue);
        assertEquals(0.0, bean.doubleValue);

        bean = MAPPER.readValue("{\"byteValue\":null, \"longValue\":null, \"floatValue\":null}",
                PrimitivesBean.class);
        assertNotNull(bean);
        assertEquals((byte) 0, bean.byteValue);
        assertEquals(0L, bean.longValue);
        assertEquals(0.0f, bean.floatValue);
    }

    @Test
    public void nullForPrimitivesNotAllowed() throws Exception
    {
        final ObjectReader reader = MAPPER
                .readerFor(PrimitivesBean.class)
                .with(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES);

        for (String type : new String[] { "byte", "short", "int", "long", "float", "double",
                "boolean", "char" }) {
            final String prop = type + "Value";
            MismatchedInputException e = assertThrows(MismatchedInputException.class,
                    () -> reader.readValue("{\""+prop+"\":null}"),
                    "Expected failure for "+type+" + null");
            verifyException(e, "Cannot map `null` into type `"+type+"`");
            verifyPath(e, prop);
        }

        // [databind#2101]: also via Creator
        MismatchedInputException e = assertThrows(MismatchedInputException.class,
                () -> reader.forType(PrimitiveCreatorBean.class)
                    .readValue(a2q("{'a': null}")),
                "Expected failure for `int` and `null`");
        verifyException(e, "Cannot map `null` into type `int`");
        verifyPath(e, "a");
    }

    private void verifyPath(MismatchedInputException e, String propName) {
        assertEquals(1, e.getPath().size());
        assertEquals(propName, e.getPath().get(0).getPropertyName());
    }

    @Test
    public void testNullForPrimitiveArrays() throws IOException
    {
        _testNullForPrimitiveArrays(boolean[].class, Boolean.FALSE);
        _testNullForPrimitiveArrays(byte[].class, Byte.valueOf((byte) 0));
        _testNullForPrimitiveArrays(char[].class, Character.valueOf((char) 0), false);
        _testNullForPrimitiveArrays(short[].class, Short.valueOf((short)0));
        _testNullForPrimitiveArrays(int[].class, Integer.valueOf(0));
        _testNullForPrimitiveArrays(long[].class, Long.valueOf(0L));
        _testNullForPrimitiveArrays(float[].class, Float.valueOf(0f));
        _testNullForPrimitiveArrays(double[].class, Double.valueOf(0d));
    }

    private void _testNullForPrimitiveArrays(Class<?> cls, Object defValue) throws IOException {
        _testNullForPrimitiveArrays(cls, defValue, true);
    }

    private void _testNullForPrimitiveArrays(Class<?> cls, Object defValue,
            boolean testEmptyString) throws IOException
    {
        final String EMPTY_STRING_JSON = "[ \"\" ]";
        final String JSON_WITH_NULL = "[ null ]";
        final String SIMPLE_NAME = "`"+cls.getSimpleName()+"`";
        final ObjectReader readerCoerceOk = MAPPER.readerFor(cls);
        final ObjectReader readerNoNulls = readerCoerceOk
                .with(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES);

        Object ob = readerCoerceOk.forType(cls).readValue(JSON_WITH_NULL);
        assertEquals(1, Array.getLength(ob));
        assertEquals(defValue, Array.get(ob, 0));
        try {
            readerNoNulls.readValue(JSON_WITH_NULL);
            fail("Should not pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "Cannot coerce `null`");
            verifyException(e, "to element of "+SIMPLE_NAME);
        }

        if (testEmptyString) {
            ob = readerCoerceOk.forType(cls).readValue(EMPTY_STRING_JSON);
            assertEquals(1, Array.getLength(ob));
            assertEquals(defValue, Array.get(ob, 0));
        }
    }

    // [databind#2197], [databind#2679]
    @Test
    public void testVoidDeser() throws Exception
    {
        // First, `Void` as bean property
        VoidBean bean = MAPPER.readValue(a2q("{'value' : 123 }"),
                VoidBean.class);
        assertNull(bean.value);

        // Then `Void` and `void` (Void.TYPE) as root values
        assertNull(MAPPER.readValue("{}", Void.class));
        assertNull(MAPPER.readValue("1234", Void.class));
        assertNull(MAPPER.readValue("[ 1, true ]", Void.class));

        assertNull(MAPPER.readValue("{}", Void.TYPE));
        assertNull(MAPPER.readValue("1234", Void.TYPE));
        assertNull(MAPPER.readValue("[ 1, true ]", Void.TYPE));
    }

    /*
    /**********************************************************
    /* Test for invalid String values
    /**********************************************************
     */

    @Test
    public void testInvalidStringCoercionFail() throws IOException
    {
        _testInvalidStringCoercionFail(boolean[].class, "boolean");
        _testInvalidStringCoercionFail(byte[].class);

        // char[] is special, cannot use generalized test here
//        _testInvalidStringCoercionFail(char[].class);
        _testInvalidStringCoercionFail(short[].class, "short");
        _testInvalidStringCoercionFail(int[].class, "int");
        _testInvalidStringCoercionFail(long[].class, "long");
        _testInvalidStringCoercionFail(float[].class, "float");
        _testInvalidStringCoercionFail(double[].class, "double");
    }

    private void _testInvalidStringCoercionFail(Class<?> cls) throws IOException
    {
        _testInvalidStringCoercionFail(cls, cls.getSimpleName());
    }

    private void _testInvalidStringCoercionFail(Class<?> cls, String targetTypeName)
            throws IOException
    {
        final String JSON = "[ \"foobar\" ]";

        try {
            MAPPER.readerFor(cls).readValue(JSON);
            fail("Should not pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "Cannot deserialize value of type `"+targetTypeName+"` from String \"foobar\"");
        }
    }

    /*
    /**********************************************************
    /* Tests for mismatch: JSON Object for scalars (not supported
    /* for JSON
    /**********************************************************
     */

    @Test
    public void testFailForScalarFromObject() throws Exception
    {
        _testFailForNumberFromObject(Byte.TYPE);
        _testFailForNumberFromObject(Short.TYPE);
        _testFailForNumberFromObject(Long.TYPE);
        _testFailForNumberFromObject(Float.TYPE);
        _testFailForNumberFromObject(Double.TYPE);
        _testFailForNumberFromObject(BigInteger.class);
        _testFailForNumberFromObject(BigDecimal.class);
    }

    private void _testFailForNumberFromObject(Class<?> targetType) throws Exception
    {
        try {
            MAPPER.readValue(a2q("{'value':12}"), targetType);
            fail("Should not pass");
        } catch (MismatchedInputException e) {
            verifyException(e, "from Object value");
            verifyException(e, ClassUtil.getClassDescription(targetType));
        }
    }
}
