package tools.jackson.databind.node;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.*;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.*;

import tools.jackson.core.*;
import tools.jackson.core.JsonParser.NumberType;
import tools.jackson.core.JsonParser.NumberTypeFP;
import tools.jackson.core.exc.InputCoercionException;
import tools.jackson.databind.*;
import tools.jackson.databind.exc.JsonNodeException;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.*;

public class TreeTraversingParserTest
    extends DatabindTestUtil
{
    static class Person {
        public String name;
        public int magicNumber;
        public List<String> kids;
    }

    @JsonIgnoreProperties(ignoreUnknown=true)
    public static class Jackson370Bean {
        public Inner inner;
    }

    public static class Inner {
        public String value;
    }

    /*
    /**********************************************************
    /* Test methods
    /**********************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    @Test
    public void testPropertyNameDoesNotExposeNumber() throws Exception
    {
        ObjectNode tree = MAPPER.createObjectNode().put("score", Double.NaN);
        try (JsonParser p = tree.traverse(ObjectReadContext.empty())) {
            assertToken(JsonToken.START_OBJECT, p.nextToken());
            assertToken(JsonToken.PROPERTY_NAME, p.nextToken());
            assertEquals("score", p.getString());
            assertNull(p.getNumberType());
            assertEquals(NumberTypeFP.UNKNOWN, p.getNumberTypeFP());
            assertFalse(p.isNaN());
            InputCoercionException e = assertThrows(InputCoercionException.class,
                    p::getNumberValue);
            verifyException(e, "PROPERTY_NAME");

            assertToken(JsonToken.VALUE_NUMBER_FLOAT, p.nextToken());
            assertEquals(NumberType.DOUBLE, p.getNumberType());
            assertTrue(p.isNaN());
        }
    }

    @Test
    public void testPropertyNameDoesNotExposeBinaryValue() throws Exception
    {
        byte[] bytes = new byte[] { 1, 2, 3 };
        ObjectNode tree = MAPPER.createObjectNode().put("data", bytes);
        try (JsonParser p = tree.traverse(ObjectReadContext.empty())) {
            assertToken(JsonToken.START_OBJECT, p.nextToken());
            assertToken(JsonToken.PROPERTY_NAME, p.nextToken());
            assertNull(p.getEmbeddedObject());
            assertNull(p.getBinaryValue());

            assertToken(JsonToken.VALUE_EMBEDDED_OBJECT, p.nextToken());
            assertArrayEquals(bytes, p.getBinaryValue());
        }
    }

    @Test
    public void testSimple() throws Exception
    {
        // For convenience, parse tree from JSON first
        final String JSON =
            "{ \"a\" : 123, \"list\" : [ 12.25, null, true, { }, [ ] ] }";
        JsonNode tree = MAPPER.readTree(JSON);
        JsonParser p = tree.traverse(ObjectReadContext.empty());

        assertNull(p.currentToken());
        assertNull(p.currentName());

        assertToken(JsonToken.START_OBJECT, p.nextToken());
        assertNull(p.currentName());
        assertEquals(JsonToken.START_OBJECT.asString(), p.getString(),
                "Expected START_OBJECT");

        assertToken(JsonToken.PROPERTY_NAME, p.nextToken());
        assertEquals("a", p.currentName());
        assertEquals("a", p.getString());

        assertToken(JsonToken.VALUE_NUMBER_INT, p.nextToken());
        assertEquals("a", p.currentName());
        assertEquals(123, p.getIntValue());
        assertEquals((short) 123, p.getShortValue());
        assertEquals(123, p.getValueAsInt(-1));
        assertEquals(123L, p.getValueAsLong(42L));
        assertEquals(BigInteger.valueOf(123L), p.getBigIntegerValue());
        assertEquals("123", p.getString());

        assertToken(JsonToken.PROPERTY_NAME, p.nextToken());
        assertEquals("list", p.currentName());
        assertEquals("list", p.getString());

        assertToken(JsonToken.START_ARRAY, p.nextToken());
        assertEquals("list", p.currentName());
        assertEquals(JsonToken.START_ARRAY.asString(), p.getString());

        assertToken(JsonToken.VALUE_NUMBER_FLOAT, p.nextToken());
        assertNull(p.currentName());
        assertEquals(12.25, p.getDoubleValue(), 0);
        assertEquals(12.25f, p.getFloatValue(), 0);
        assertEquals(NumberType.DOUBLE, p.getNumberType());
        assertEquals(NumberTypeFP.DOUBLE64, p.getNumberTypeFP());
        assertFalse(p.isNaN());
        assertEquals((short) 12, p.getShortValue());
        assertEquals(12, p.getIntValue());
        assertEquals(12, p.getValueAsInt(1));
        assertEquals(12L, p.getLongValue());
        assertEquals(12L, p.getValueAsLong(2L));
        assertEquals("12.25", p.getString());

        assertToken(JsonToken.VALUE_NULL, p.nextToken());
        assertNull(p.currentName());
        assertNull(p.getNumberType());
        assertEquals(NumberTypeFP.UNKNOWN, p.getNumberTypeFP());
        assertEquals(JsonToken.VALUE_NULL.asString(), p.getString());

        assertToken(JsonToken.VALUE_TRUE, p.nextToken());
        assertNull(p.currentName());
        assertTrue(p.getBooleanValue());
        try {
            p.getValueAsInt(1);
            fail("Should not pass");
        } catch (InputCoercionException e) {
            verifyException(e, "Current token (VALUE_TRUE) not numeric, cannot use numeric value accessors");
        }
        try {
            p.getValueAsLong(2L);
            fail("Should not pass");
        } catch (InputCoercionException e) {
            verifyException(e, "Current token (VALUE_TRUE) not numeric, cannot use numeric value accessors");
        }
        assertNull(p.getNumberType());
        assertEquals(NumberTypeFP.UNKNOWN, p.getNumberTypeFP());
        assertEquals(JsonToken.VALUE_TRUE.asString(), p.getString());

        assertToken(JsonToken.START_OBJECT, p.nextToken());
        assertNull(p.currentName());
        assertToken(JsonToken.END_OBJECT, p.nextToken());
        assertNull(p.currentName());

        assertToken(JsonToken.START_ARRAY, p.nextToken());
        assertNull(p.currentName());
        assertToken(JsonToken.END_ARRAY, p.nextToken());
        assertNull(p.currentName());

        assertToken(JsonToken.END_ARRAY, p.nextToken());

        assertToken(JsonToken.END_OBJECT, p.nextToken());
        assertNull(p.currentName());

        assertNull(p.nextToken());

        p.close();
        assertTrue(p.isClosed());
    }

    @Test
    public void testArray() throws Exception
    {
        // For convenience, parse tree from JSON first
        JsonParser p = MAPPER.readTree("[]").traverse(ObjectReadContext.empty());
        assertToken(JsonToken.START_ARRAY, p.nextToken());
        assertToken(JsonToken.END_ARRAY, p.nextToken());
        p.close();

        p = MAPPER.readTree("[[]]").traverse(ObjectReadContext.empty());
        assertToken(JsonToken.START_ARRAY, p.nextToken());
        assertToken(JsonToken.START_ARRAY, p.nextToken());
        assertToken(JsonToken.END_ARRAY, p.nextToken());
        assertToken(JsonToken.END_ARRAY, p.nextToken());
        p.close();

        p = MAPPER.readTree("[[ 12.1 ]]").traverse(ObjectReadContext.empty());
        assertToken(JsonToken.START_ARRAY, p.nextToken());
        assertToken(JsonToken.START_ARRAY, p.nextToken());
        assertToken(JsonToken.VALUE_NUMBER_FLOAT, p.nextToken());
        assertToken(JsonToken.END_ARRAY, p.nextToken());
        assertToken(JsonToken.END_ARRAY, p.nextToken());
        p.close();
    }

    @Test
    public void testNested() throws Exception
    {
        // For convenience, parse tree from JSON first
        final String JSON =
            "{\"coordinates\":[[[-3,\n1],[179.859681,51.175092]]]}"
            ;
        JsonNode tree = MAPPER.readTree(JSON);
        JsonParser p = tree.traverse(ObjectReadContext.empty());
        assertToken(JsonToken.START_OBJECT, p.nextToken());
        assertToken(JsonToken.PROPERTY_NAME, p.nextToken());

        assertToken(JsonToken.START_ARRAY, p.nextToken());
        assertToken(JsonToken.START_ARRAY, p.nextToken());

        assertToken(JsonToken.START_ARRAY, p.nextToken());
        assertToken(JsonToken.VALUE_NUMBER_INT, p.nextToken());
        assertToken(JsonToken.VALUE_NUMBER_INT, p.nextToken());
        assertToken(JsonToken.END_ARRAY, p.nextToken());

        assertToken(JsonToken.START_ARRAY, p.nextToken());
        assertToken(JsonToken.VALUE_NUMBER_FLOAT, p.nextToken());
        assertToken(JsonToken.VALUE_NUMBER_FLOAT, p.nextToken());
        assertToken(JsonToken.END_ARRAY, p.nextToken());

        assertToken(JsonToken.END_ARRAY, p.nextToken());
        assertToken(JsonToken.END_ARRAY, p.nextToken());

        assertToken(JsonToken.END_OBJECT, p.nextToken());
        p.close();
    }

    /**
     * Unit test that verifies that we can (re)parse sample document
     * from JSON specification.
     */
    @Test
    public void testSpecDoc() throws Exception
    {
        JsonNode tree = MAPPER.readTree(SAMPLE_DOC_JSON_SPEC);
        JsonParser p = tree.traverse(ObjectReadContext.empty());
        verifyJsonSpecSampleDoc(p, true);
        p.close();
    }

    @Test
    public void testBinaryPojo() throws Exception
    {
        byte[] inputBinary = new byte[] { 1, 2, 100 };
        POJONode n = new POJONode(inputBinary);
        try (JsonParser p = n.traverse(ObjectReadContext.empty())) {
            assertNull(p.currentToken());
            assertToken(JsonToken.VALUE_EMBEDDED_OBJECT, p.nextToken());
            byte[] data = p.getBinaryValue();
            assertNotNull(data);
            assertArrayEquals(inputBinary, data);
            Object pojo = p.getEmbeddedObject();
            assertSame(data, pojo);

            // and for code coverage
            ByteArrayOutputStream bout = new ByteArrayOutputStream();
            int count = p.readBinaryValue(Base64Variants.getDefaultVariant(), bout);
            assertEquals(data.length, count);
            assertArrayEquals(inputBinary, bout.toByteArray());
        }
    }

    @Test
    public void testBinaryNode() throws Exception
    {
        byte[] inputBinary = new byte[] { 0, -5 };
        BinaryNode n = new BinaryNode(inputBinary);
        JsonParser p = n.traverse(ObjectReadContext.empty());

        assertNull(p.currentToken());
        // exposed as POJO... not as VALUE_STRING
        assertToken(JsonToken.VALUE_EMBEDDED_OBJECT, p.nextToken());
        byte[] data = p.getBinaryValue();
        assertNotNull(data);
        assertArrayEquals(inputBinary, data);

        // but as importantly, can be viewed as base64 encoded thing:
        assertEquals("APs=", p.getString());

        assertNull(p.nextToken());
        p.close();
    }

    @Test
    public void testTextAsBinary() throws Exception
    {
        StringNode n = new StringNode("   APs=\n");
        JsonParser p = n.traverse(ObjectReadContext.empty());
        assertNull(p.currentToken());
        assertToken(JsonToken.VALUE_STRING, p.nextToken());
        byte[] data = p.getBinaryValue();
        assertNotNull(data);
        assertArrayEquals(new byte[] { 0, -5 }, data);

        assertNull(p.nextToken());
        p.close();
        assertTrue(p.isClosed());

        // Also: let's verify we get an exception for garbage...
        n = new StringNode("?!??");
        p = n.traverse(ObjectReadContext.empty());
        assertToken(JsonToken.VALUE_STRING, p.nextToken());
        try {
            p.getBinaryValue();
        } catch (JsonNodeException e) {
            verifyException(e, "method `binaryValue()` cannot coerce value");
            verifyException(e, "Illegal character");
        }
        p.close();
    }

    /**
     * Very simple test case to verify that tree-to-POJO
     * conversion works ok
     */
    @Test
    public void testDataBind() throws Exception
    {
        JsonNode tree = MAPPER.readTree
            ("""
             { "name" : "Tatu",\s
             "magicNumber" : 42,\
             "kids" : [ "Leo", "Lila", "Leia" ]\s
             }
             """);
        Person tatu = MAPPER.treeToValue(tree, Person.class);
        assertNotNull(tatu);
        assertEquals(42, tatu.magicNumber);
        assertEquals("Tatu", tatu.name);
        assertNotNull(tatu.kids);
        assertEquals(3, tatu.kids.size());
        assertEquals("Leo", tatu.kids.get(0));
        assertEquals("Lila", tatu.kids.get(1));
        assertEquals("Leia", tatu.kids.get(2));
    }

    @Test
    public void testSkipChildrenWrt370() throws Exception
    {
        ObjectNode n = MAPPER.createObjectNode();
        n.putObject("inner").put("value", "test");
        n.putObject("unknown").putNull("inner");
        Jackson370Bean obj = MAPPER.readValue(n.traverse(ObjectReadContext.empty()), Jackson370Bean.class);
        assertNotNull(obj.inner);
        assertEquals("test", obj.inner.value);
    }

    // // // Numeric coercion checks, [databind#2189]

    @Test
    public void testFractionalNumbersTruncateLikeStreamingParser() throws Exception
    {
        for (String input : List.of("1.5", "-1.5", "255.9", "32767.9")) {
            try (JsonParser tree = MAPPER.treeAsTokens(MAPPER.readTree(input));
                    JsonParser stream = MAPPER.createParser(input)) {
                assertToken(JsonToken.VALUE_NUMBER_FLOAT, tree.nextToken());
                assertToken(JsonToken.VALUE_NUMBER_FLOAT, stream.nextToken());
                if (stream.getIntValue() <= 255) {
                    assertEquals(stream.getByteValue(), tree.getByteValue());
                }
                assertEquals(stream.getShortValue(), tree.getShortValue());
                assertEquals(stream.getIntValue(), tree.getIntValue());
                assertEquals(stream.getLongValue(), tree.getLongValue());
                assertEquals(stream.getBigIntegerValue(), tree.getBigIntegerValue());
            }
        }
    }

    // [databind#6558]
    @Test
    public void nonFiniteAsBigIntegerFails() throws Exception
    {
        final JsonNodeFactory nodes = MAPPER.getNodeFactory();
        for (JsonNode node : List.of(nodes.numberNode(Double.NaN),
                nodes.numberNode(Double.POSITIVE_INFINITY),
                nodes.numberNode(Float.NEGATIVE_INFINITY))) {
            try (JsonParser p = MAPPER.treeAsTokens(node)) {
                p.nextToken();
                InputCoercionException e = assertThrows(InputCoercionException.class,
                        p::getBigIntegerValue);
                verifyException(e, "Non-finite value cannot be converted to `BigInteger`");
            }
        }
    }

    @Test
    public void testNumberOverflowInt() throws Exception
    {
        final long tooBig = 1L + Integer.MAX_VALUE;
        try (final JsonParser p = MAPPER.readTree("[ "+tooBig+" ]").traverse(ObjectReadContext.empty())) {
            assertToken(JsonToken.START_ARRAY, p.nextToken());
            assertToken(JsonToken.VALUE_NUMBER_INT, p.nextToken());
            assertEquals(NumberType.LONG, p.getNumberType());
            try {
                p.getIntValue();
                fail("Expected failure for `int` overflow");
            } catch (InputCoercionException e) {
                verifyException(e, "Numeric value ("+tooBig+") out of range of `int`");
            }
        }
        try (final JsonParser p = MAPPER.readTree("{ \"value\" : "+tooBig+" }").traverse(ObjectReadContext.empty())) {
            assertToken(JsonToken.START_OBJECT, p.nextToken());
            assertToken(JsonToken.PROPERTY_NAME, p.nextToken());
            assertToken(JsonToken.VALUE_NUMBER_INT, p.nextToken());
            assertEquals(NumberType.LONG, p.getNumberType());
            try {
                p.getIntValue();
                fail("Expected failure for `int` overflow");
            } catch (InputCoercionException e) {
                verifyException(e, "Numeric value ("+tooBig+") out of range of `int`");
            }
        }
        // But also from floating-point
        final String tooBig2 = "1.0e10";
        try (final JsonParser p = MAPPER.readTree("[ "+tooBig2+" ]").traverse(ObjectReadContext.empty())) {
            assertToken(JsonToken.START_ARRAY, p.nextToken());
            assertToken(JsonToken.VALUE_NUMBER_FLOAT, p.nextToken());
            assertEquals(NumberType.DOUBLE, p.getNumberType());
            try {
                p.getIntValue();
                fail("Expected failure for `int` overflow");
            } catch (InputCoercionException e) {
                verifyException(e, "Numeric value ("+tooBig2+") out of range of `int`");
            }
        }
    }

    @Test
    public void testNumberOverflowLong() throws Exception
    {
        final BigInteger tooBig = BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE);
        try (final JsonParser p = MAPPER.readTree("[ "+tooBig+" ]").traverse(ObjectReadContext.empty())) {
            assertToken(JsonToken.START_ARRAY, p.nextToken());
            assertToken(JsonToken.VALUE_NUMBER_INT, p.nextToken());
            assertEquals(NumberType.BIG_INTEGER, p.getNumberType());
            try {
                p.getLongValue();
                fail("Expected failure for `long` overflow");
            } catch (InputCoercionException e) {
                verifyException(e, "Numeric value ("+tooBig+") out of range of `long`");
            }
        }
        try (final JsonParser p = MAPPER.readTree("{ \"value\" : "+tooBig+" }").traverse(ObjectReadContext.empty())) {
            assertToken(JsonToken.START_OBJECT, p.nextToken());
            assertToken(JsonToken.PROPERTY_NAME, p.nextToken());
            assertToken(JsonToken.VALUE_NUMBER_INT, p.nextToken());
            assertEquals(NumberType.BIG_INTEGER, p.getNumberType());
            try {
                p.getLongValue();
                fail("Expected failure for `long` overflow");
            } catch (InputCoercionException e) {
                verifyException(e, "Numeric value ("+tooBig+") out of range of `long`");
            }
        }
        // But also from floating-point
        final String tooBig2 = "1.0e30";
        try (final JsonParser p = MAPPER.readTree("[ "+tooBig2+" ]").traverse(ObjectReadContext.empty())) {
            assertToken(JsonToken.START_ARRAY, p.nextToken());
            assertToken(JsonToken.VALUE_NUMBER_FLOAT, p.nextToken());
            assertEquals(NumberType.DOUBLE, p.getNumberType());
            try {
                p.getLongValue();
                fail("Expected failure for `long` overflow");
            } catch (InputCoercionException e) {
                verifyException(e, "Numeric value ("+tooBig2+") out of range of `long`");
            }
        }

        // Plus, wrt [databind#2393], NON-failing cases
        final long[] okValues = new long[] { 1L+Integer.MAX_VALUE, -1L + Integer.MIN_VALUE,
                Long.MAX_VALUE, Long.MIN_VALUE };
        for (long okValue : okValues) {
            try (final JsonParser p = MAPPER.readTree("{ \"value\" : "+okValue+" }").traverse(ObjectReadContext.empty())) {
                assertToken(JsonToken.START_OBJECT, p.nextToken());
                assertToken(JsonToken.PROPERTY_NAME, p.nextToken());
                assertToken(JsonToken.VALUE_NUMBER_INT, p.nextToken());
                assertEquals(NumberType.LONG, p.getNumberType());
                assertEquals(okValue, p.getLongValue());
                assertToken(JsonToken.END_OBJECT, p.nextToken());
            }
        }
    }

    static class DoubleFloatBean {
        public double d;
        public float f;
    }

    private static final String HUGE_INT = "1" + "0".repeat(400);

    // Like streaming parsers, must return +/-Infinity for values outside of
    // `double` (or `float`) range, instead of failing with `JsonNodeException`
    @Test
    public void doubleAndFloatOutOfRange() throws Exception
    {
        _verifyInfinite(Double.POSITIVE_INFINITY, DecimalNode.valueOf(new BigDecimal("1e309")));
        _verifyInfinite(Double.NEGATIVE_INFINITY, DecimalNode.valueOf(new BigDecimal("-1e309")));
        _verifyInfinite(Double.POSITIVE_INFINITY, BigIntegerNode.valueOf(new BigInteger(HUGE_INT)));
        _verifyInfinite(Double.NEGATIVE_INFINITY, BigIntegerNode.valueOf(new BigInteger("-" + HUGE_INT)));
    }

    private void _verifyInfinite(double exp, JsonNode n) throws Exception
    {
        try (JsonParser p = n.traverse(ObjectReadContext.empty())) {
            assertNotNull(p.nextToken());
            assertEquals(exp, p.getDoubleValue());
            assertEquals((float) exp, p.getFloatValue());
        }
    }

    // `double` in range, but beyond `float` range
    @Test
    public void floatOutOfRangeFromDouble() throws Exception
    {
        try (JsonParser p = DoubleNode.valueOf(1e300).traverse(ObjectReadContext.empty())) {
            assertNotNull(p.nextToken());
            assertEquals(1e300, p.getDoubleValue());
            assertEquals(Float.POSITIVE_INFINITY, p.getFloatValue());
        }
    }

    // `treeToValue()` must give same result as `readValue()`
    @Test
    public void doubleAndFloatOutOfRangeViaTreeToValue() throws Exception
    {
        ObjectMapper mapper = jsonMapperBuilder()
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .build();
        for (String num : List.of("1e309", HUGE_INT)) {
            String json = """
                    {"d":%s,"f":%s}
                    """.formatted(num, num);
            DoubleFloatBean fromText = mapper.readValue(json, DoubleFloatBean.class);
            DoubleFloatBean fromTree = mapper.treeToValue(mapper.readTree(json), DoubleFloatBean.class);
            assertEquals(Double.POSITIVE_INFINITY, fromText.d);
            assertEquals(fromText.d, fromTree.d);
            assertEquals(fromText.f, fromTree.f);
        }
    }
}
