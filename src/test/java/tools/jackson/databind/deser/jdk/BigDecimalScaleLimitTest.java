package tools.jackson.databind.deser.jdk;

import java.io.StringReader;
import java.math.BigDecimal;
import java.util.Map;
import java.util.TreeMap;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.junit.jupiter.api.Test;

import tools.jackson.core.JsonParser;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.exc.StreamConstraintsException;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.testutil.DatabindTestUtil;
import tools.jackson.databind.util.TokenBuffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

// [databind#6488]
public class BigDecimalScaleLimitTest extends DatabindTestUtil
{
    private final static String HUGE_SCALE_VALUE = "1e2000000000";
    private final static String IN_LIMIT_SCALE_VALUE = "1e100000";
    private final static String PARSER_SCALE_VALUE = "1e100";

    static class BigDecimalCreatorWrapper {
        final BigDecimal value;

        @JsonCreator
        BigDecimalCreatorWrapper(@JsonProperty("value") BigDecimal value) {
            this.value = value;
        }
    }

    static class BigDecimalDelegatingWrapper {
        final BigDecimal value;

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        BigDecimalDelegatingWrapper(BigDecimal value) {
            this.value = value;
        }
    }

    static class BigDecimalScalarWrapper {
        final BigDecimal value;

        @JsonCreator
        BigDecimalScalarWrapper(BigDecimal value) {
            this.value = value;
        }
    }

    private final ObjectMapper DEFAULT_MAPPER = newJsonMapper();

    private final ObjectMapper LIMITED_MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.FAIL_ON_BIG_DECIMAL_SCALE_OVERFLOW)
            .build();

    private final ObjectMapper LIMITED_UNTYPED_MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.FAIL_ON_BIG_DECIMAL_SCALE_OVERFLOW)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();

    private final ObjectMapper LIMITED_REMAPPED_UNTYPED_MAPPER = jsonMapperBuilder()
            .enable(DeserializationFeature.FAIL_ON_BIG_DECIMAL_SCALE_OVERFLOW)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .addModule(new SimpleModule().addAbstractTypeMapping(Map.class, TreeMap.class))
            .build();

    @Test
    public void limitDisabledByDefault() throws Exception
    {
        assertEquals(-2_000_000_000,
                DEFAULT_MAPPER.readValue(HUGE_SCALE_VALUE, BigDecimal.class).scale());
    }

    @Test
    public void limitForTypedBigDecimal() throws Exception
    {
        _verifyLimited(() -> LIMITED_MAPPER.readValue("""
                %s
                """.formatted(HUGE_SCALE_VALUE), BigDecimal.class));
        _verifyLimited(() -> LIMITED_MAPPER.readValue("""
                "%s"
                """.formatted(HUGE_SCALE_VALUE), BigDecimal.class));
    }

    @Test
    public void limitForUntypedBigDecimal() throws Exception
    {
        _verifyLimited(() -> LIMITED_UNTYPED_MAPPER.readValue("""
                %s
                """.formatted(HUGE_SCALE_VALUE), Number.class));
        _verifyLimited(() -> LIMITED_UNTYPED_MAPPER.readValue("""
                %s
                """.formatted(HUGE_SCALE_VALUE), Object.class));
        _verifyLimited(() -> LIMITED_MAPPER.treeToValue(
                JsonNodeFactory.instance.numberNode(new BigDecimal(HUGE_SCALE_VALUE)),
                Number.class));
        _verifyLimited(() -> LIMITED_UNTYPED_MAPPER.readValue("""
                "%s"
                """.formatted(HUGE_SCALE_VALUE), Number.class));
    }

    @Test
    public void limitForUntypedDeserializerWithRemappedContainers() throws Exception
    {
        _verifyLimited(() -> LIMITED_REMAPPED_UNTYPED_MAPPER.readValue("""
                {"value": %s}
                """.formatted(HUGE_SCALE_VALUE), Object.class));
    }

    @Test
    public void limitForBigDecimalMapKey() throws Exception
    {
        _verifyLimited(() -> LIMITED_MAPPER.readValue("""
                {"%s": "value"}
                """.formatted(HUGE_SCALE_VALUE),
                new TypeReference<Map<BigDecimal, String>>() { }));
    }

    @Test
    public void limitForBigDecimalCreator() throws Exception
    {
        _verifyLimited(() -> LIMITED_MAPPER.readValue("""
                {"value": %s}
                """.formatted(HUGE_SCALE_VALUE),
                BigDecimalCreatorWrapper.class));
        _verifyLimited(() -> LIMITED_MAPPER.treeToValue(
                JsonNodeFactory.instance.numberNode(new BigDecimal(HUGE_SCALE_VALUE)),
                BigDecimalDelegatingWrapper.class));
        _verifyLimited(() -> LIMITED_MAPPER.treeToValue(
                JsonNodeFactory.instance.numberNode(new BigDecimal(HUGE_SCALE_VALUE)),
                BigDecimalScalarWrapper.class));
    }

    @Test
    public void baseNodeDeserializerValidatesBigDecimalTokenBufferValue() throws Exception
    {
        try (TokenBuffer buffer = TokenBuffer.forGeneration()) {
            buffer.writeNumber(new BigDecimal(HUGE_SCALE_VALUE));
            try (JsonParser parser = buffer.asParser()) {
                parser.nextToken();
                assertEquals(JsonParser.NumberTypeFP.BIG_DECIMAL, parser.getNumberTypeFP());
                _verifyLimited(() -> LIMITED_MAPPER.readTree(parser));
            }
        }
    }

    @Test
    public void parserConstraintsOverrideMapperFactoryConstraints() throws Exception
    {
        StreamReadConstraints highLimit = new BigIntegerScaleConstraints(200);
        StreamReadConstraints lowLimit = new BigIntegerScaleConstraints(20);
        ObjectMapper mapperWithHighLimit = JsonMapper.builder(JsonFactory.builder()
                        .streamReadConstraints(highLimit).build())
                .enable(DeserializationFeature.FAIL_ON_BIG_DECIMAL_SCALE_OVERFLOW).build();
        ObjectMapper mapperWithLowLimit = JsonMapper.builder(JsonFactory.builder()
                        .streamReadConstraints(lowLimit).build())
                .enable(DeserializationFeature.FAIL_ON_BIG_DECIMAL_SCALE_OVERFLOW).build();
        JsonFactory lowLimitFactory = JsonFactory.builder().streamReadConstraints(lowLimit).build();
        JsonFactory highLimitFactory = JsonFactory.builder().streamReadConstraints(highLimit).build();

        try (JsonParser parser = lowLimitFactory.createParser(new StringReader(PARSER_SCALE_VALUE))) {
            StreamConstraintsException thrown = assertThrows(StreamConstraintsException.class,
                    () -> mapperWithHighLimit.readValue(parser, BigDecimal.class));
            verifyException(thrown, "BigDecimal scale", "magnitude exceeds the maximum allowed");
            assertNotNull(thrown.getLocation());
        }
        try (JsonParser parser = highLimitFactory.createParser(new StringReader(PARSER_SCALE_VALUE))) {
            assertEquals(-100, mapperWithLowLimit.readValue(parser, BigDecimal.class).scale());
        }
    }

    @Test
    public void inMemoryConversionsUseTheirParserConstraints() throws Exception
    {
        BigDecimal excessiveScale = new BigDecimal(HUGE_SCALE_VALUE);
        _verifyLimited(() -> LIMITED_UNTYPED_MAPPER.convertValue(
                Map.of("value", excessiveScale), new TypeReference<Map<String, Object>>() { }));
        _verifyLimited(() -> LIMITED_MAPPER.treeToValue(
                JsonNodeFactory.instance.numberNode(excessiveScale), BigDecimal.class));
        _verifyLimited(() -> LIMITED_UNTYPED_MAPPER.updateValue(
                new TreeMap<String, Object>(), Map.of("value", excessiveScale)));
    }

    @Test
    public void valueAtScaleLimitAccepted() throws Exception
    {
        assertEquals(-100_000,
                LIMITED_MAPPER.readValue(IN_LIMIT_SCALE_VALUE, BigDecimal.class).scale());
    }

    private interface ReadOperation {
        Object read() throws Exception;
    }

    private static class BigIntegerScaleConstraints extends StreamReadConstraints {
        private final int maxBigIntegerScale;

        BigIntegerScaleConstraints(int maxBigIntegerScale) {
            super(DEFAULT_MAX_DEPTH, DEFAULT_MAX_DOC_LEN, DEFAULT_MAX_TOKEN_COUNT,
                    DEFAULT_MAX_NUM_LEN, DEFAULT_MAX_STRING_LEN, DEFAULT_MAX_NAME_LEN);
            this.maxBigIntegerScale = maxBigIntegerScale;
        }

        @Override
        public int getMaxBigIntegerScale() {
            return maxBigIntegerScale;
        }
    }

    private void _verifyLimited(ReadOperation operation) throws Exception
    {
        try {
            operation.read();
            fail("Should not accept a BigDecimal with excessive scale");
        } catch (StreamConstraintsException e) {
            verifyException(e, "BigDecimal scale", "magnitude exceeds the maximum allowed");
        }
    }
}
