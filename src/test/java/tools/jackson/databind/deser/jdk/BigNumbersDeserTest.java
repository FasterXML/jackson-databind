package tools.jackson.databind.deser.jdk;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.exc.StreamConstraintsException;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.testutil.DatabindTestUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

public class BigNumbersDeserTest
    extends DatabindTestUtil
{
    static class BigIntegerWrapper {
        public BigInteger number;
    }

    static class BigDecimalWrapper {
        public BigDecimal number;
    }

    // Type id after number: number gets buffered
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = PolyDecimal.class, name = "dec"),
        @JsonSubTypes.Type(value = PolyString.class, name = "str")
    })
    static class PolyBase { }

    static class PolyDecimal extends PolyBase {
        public BigDecimal number;
    }

    static class PolyString extends PolyBase {
        public String number;
    }

    /*
    /**********************************************************
    /* Test methods
    /**********************************************************
     */

    private final ObjectMapper MAPPER = newJsonMapper();

    private ObjectMapper newJsonMapperWithUnlimitedNumberSizeSupport() {
        JsonFactory jsonFactory = JsonFactory.builder()
                .streamReadConstraints(StreamReadConstraints.builder().maxNumberLength(Integer.MAX_VALUE).build())
                .build();
        return JsonMapper.builder(jsonFactory).build();
    }

    @Test
    public void tooLongNumbers() throws Exception
    {
        final ObjectMapper unlimited = newJsonMapperWithUnlimitedNumberSizeSupport();
        for (Object[] testCase : new Object[][] {
                { "d", DoubleWrapper.class },
                { "number", BigDecimalWrapper.class },
                { "number", BigIntegerWrapper.class }
        }) {
            final String json = generateJson((String) testCase[0]);
            final Class<?> type = (Class<?>) testCase[1];
            StreamConstraintsException e = assertThrows(StreamConstraintsException.class,
                    () -> MAPPER.readValue(json, type), type.getSimpleName());
            verifyException(e, "Number value length", "exceeds the maximum allowed");

            // but fine with unlimited length
            assertNotNull(unlimited.readValue(json, type));
        }
    }

    // [databind#6165]
    // Number length limits must apply to `BigInteger`/`BigDecimal` used as Map keys,
    // not just as values: the key path fed strings straight to the O(n^2)
    // `BigInteger(String)`/`BigDecimal(String)` constructors, bounded only by the far
    // larger max-name-length limit.
    @Test
    public void numbersAsMapKeyTooLong() throws Exception
    {
        _verifyKeyTooLong(MAPPER, "1".repeat(1200), new TypeReference<Map<BigInteger, String>>() { });
        _verifyKeyTooLong(MAPPER, "1".repeat(1200), new TypeReference<Map<BigDecimal, String>>() { });
        // Same limit applies to `Float`/`Double` keys as well
        _verifyKeyTooLong(MAPPER, "1".repeat(1200), new TypeReference<Map<Double, String>>() { });
        _verifyKeyTooLong(MAPPER, "1".repeat(1200), new TypeReference<Map<Float, String>>() { });

        // Limit is configurable for keys just like it is for values
        JsonFactory f = JsonFactory.builder()
                .streamReadConstraints(StreamReadConstraints.builder().maxNumberLength(20).build())
                .build();
        // 25 digits: acceptable with defaults, too long here
        _verifyKeyTooLong(JsonMapper.builder(f).build(), "1".repeat(25),
                new TypeReference<Map<BigInteger, String>>() { });
    }

    @Test
    public void bigNumberMapKeysWithinLimit() throws Exception
    {
        Map<BigInteger, String> mi = MAPPER.readValue("{\"12345678901234567890\":\"a\"}",
                new TypeReference<Map<BigInteger, String>>() { });
        assertEquals("a", mi.get(new BigInteger("12345678901234567890")));

        Map<BigDecimal, String> md = MAPPER.readValue("{\"3.14159265358979\":\"b\"}",
                new TypeReference<Map<BigDecimal, String>>() { });
        assertEquals("b", md.get(new BigDecimal("3.14159265358979")));
    }

    // Limit is inclusive: key of exactly `maxNumberLength` digits still accepted,
    // one digit more is not
    @Test
    public void mapKeyAtLengthLimit() throws Exception
    {
        final int maxLen = StreamReadConstraints.defaults().getMaxNumberLength();
        final String key = "1".repeat(maxLen);

        Map<BigInteger, String> m = MAPPER.readValue("{\"" + key + "\":\"a\"}",
                new TypeReference<Map<BigInteger, String>>() { });
        assertEquals("a", m.get(new BigInteger(key)));

        _verifyKeyTooLong(MAPPER, "1".repeat(maxLen + 1),
                new TypeReference<Map<BigInteger, String>>() { });
    }

    // Malformed (but short enough) keys must still fail as regular "weird key" problems
    @Test
    public void malformedBigNumberMapKey() throws Exception
    {
        try {
            MAPPER.readValue("{\"abc\":\"a\"}", new TypeReference<Map<BigInteger, String>>() { });
            fail("expected InvalidFormatException");
        } catch (InvalidFormatException e) {
            verifyException(e, "Cannot deserialize Map key of type `java.math.BigInteger`");
        }
    }

    private void _verifyKeyTooLong(ObjectMapper mapper, String key, TypeReference<?> targetType)
        throws Exception
    {
        try {
            mapper.readValue("{\"" + key + "\":\"x\"}", targetType);
            fail("expected StreamConstraintsException");
        } catch (StreamConstraintsException e) {
            verifyException(e, "Number value length ("+key.length()+") exceeds the maximum allowed");
        }
    }

    // [databind#6488]
    @Test
    public void bigDecimalScaleUnlimitedByDefault() throws Exception
    {
        final BigDecimal exp = new BigDecimal("1e10000000");
        assertEquals(exp, MAPPER.readValue("1e10000000", BigDecimal.class));
        assertEquals(exp, MAPPER.readValue("\"1e10000000\"", BigDecimal.class));
    }

    // [databind#6488]
    @Test
    public void bigDecimalScaleLimit() throws Exception
    {
        final ObjectMapper mapper = _scaleLimitedMapper();
        final TypeReference<?> keyType = new TypeReference<Map<BigDecimal, String>>() { };

        // Within limit
        final BigDecimal max = new BigDecimal("1e100");
        assertEquals(max, mapper.readValue("\"1e100\"", BigDecimal.class));
        assertEquals(max, mapper.readValue("\"1e100\"", Number.class));
        assertEquals(Map.of(max, "x"), mapper.readValue("{\"1e100\":\"x\"}", keyType));

        for (String num : new String[] { "1e101", "1e-101" }) {
            final String quoted = q(num);
            // Numbers: checked by parser
            _verifyScaleTooBig(() -> mapper.readValue(num, BigDecimal.class));
            _verifyScaleTooBig(() -> mapper.readValue(num, Object.class));
            _verifyScaleTooBig(() -> mapper.readTree(num));
            // Strings, keys: checked by deserializers
            _verifyScaleTooBig(() -> mapper.readValue(quoted, BigDecimal.class));
            _verifyScaleTooBig(() -> mapper.readValue(quoted, Number.class));
            _verifyScaleTooBig(() -> mapper.readValue("{" + quoted + ":\"x\"}", keyType));
            // Buffered numbers: checked by `TokenBuffer`
            _verifyScaleTooBig(() -> mapper.readValue("""
                    {"number":%s,"type":"dec"}
                    """.formatted(num), PolyBase.class));
        }

        // `BigInteger` from floating-point number is read via `BigDecimal`, so also limited
        _verifyScaleTooBig(() -> mapper.readValue("1e101", BigInteger.class));
        // but `double` is not
        assertEquals(1e101, mapper.readValue("1e101", Double.class));

        // Keys of `JsonNode`s are not checked when read, so need to be on conversion
        final JsonNode tree = mapper.readTree("""
                {"1e101":"x"}
                """);
        _verifyScaleTooBig(() -> mapper.treeToValue(tree, mapper.constructType(keyType)));
    }

    // [databind#6488]: no `BigDecimal` exposed, so no limit: whether buffered or not
    @Test
    public void bigDecimalScaleLimitNotForStrings() throws Exception
    {
        final ObjectMapper mapper = _scaleLimitedMapper();
        for (String json : new String[] {
                """
                {"type":"str","number":1e101}
                """,
                """
                {"number":1e101,"type":"str"}
                """ }) {
            PolyString result = (PolyString) mapper.readValue(json, PolyBase.class);
            assertEquals("1e101", result.number);
        }
    }

    // [databind#6488]: values never decoded from input are exempt
    @Test
    public void bigDecimalScaleLimitNotForConversions() throws Exception
    {
        final ObjectMapper mapper = _scaleLimitedMapper();
        final BigDecimal value = new BigDecimal("1e101");
        assertEquals(value, mapper.convertValue(value, BigDecimal.class));
        assertEquals(Map.of("a", value), mapper.convertValue(Map.of("a", value), Object.class));
        assertEquals(value, mapper.treeToValue(
                mapper.getNodeFactory().numberNode(value), BigDecimal.class));
        // also as keys
        final Map<BigDecimal, String> map = Map.of(value, "x");
        assertEquals(map, mapper.convertValue(map,
                new TypeReference<Map<BigDecimal, String>>() { }));
    }

    private ObjectMapper _scaleLimitedMapper() {
        return JsonMapper.builder(JsonFactory.builder()
                    .streamReadConstraints(StreamReadConstraints.builder()
                            .maxBigDecimalScale(100).build())
                    .build())
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .build();
    }

    private void _verifyScaleTooBig(Executable op) {
        verifyException(assertThrows(StreamConstraintsException.class, op),
                "magnitude exceeds the maximum allowed (100");
    }

    // [databind#4435], [databind#4577]
    @Test
    public void numberStartingOrEndingWithDot() throws Exception {
        _testNumberWith(".555555555555555555555555555555");
        _testNumberWith("-.555555555555555555555555555555");
        _testNumberWith("+.555555555555555555555555555555");
        _testNumberWith("55.");
        _testNumberWith("-55.");
        _testNumberWith("+55.");
    }

    private void _testNumberWith(String num) throws Exception
    {
        BigDecimal exp = new BigDecimal(num);
        BigDecimalWrapper w = MAPPER.readValue("{\"number\":\"" + num + "\"}", BigDecimalWrapper.class);
        assertEquals(exp, w.number);
    }

    private String generateJson(final String fieldName) {
        final int len = 1200;
        final StringBuilder sb = new StringBuilder();
        sb.append("{\"")
                .append(fieldName)
                .append("\": ");
        for (int i = 0; i < len; i++) {
            sb.append(1);
        }
        sb.append("}");
        return sb.toString();
    }
}
